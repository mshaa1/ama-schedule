package it.orari.ama

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.MonthDay

/** Logica pura del widget: niente Android qui, così si può testare sul PC. */

enum class Direzione { ANDATA, RITORNO }

/** Le corse di una linea a una fermata, in ordine di orario. */
data class Gruppo(val fermata: String, val linea: String, val orari: List<LocalTime>)

data class Orari(val andata: List<Gruppo>, val ritorno: List<Gruppo>) {
    fun per(direzione: Direzione) = if (direzione == Direzione.ANDATA) andata else ritorno
}

data class Riga(val fermata: String, val linea: String, val orari: List<LocalTime>)

sealed interface Contenuto {
    /** Corse nella prossima ora. */
    data class Finestra(val righe: List<Riga>) : Contenuto
    /** Nessuna corsa nell'ora: la prima corsa successiva. */
    data class Prossima(val riga: Riga) : Contenuto
    data object FineServizio : Contenuto
    data object Festivo : Contenuto
}

object Regole {
    val ORA_RESET: LocalTime = LocalTime.of(4, 0)
    const val FINESTRA_MINUTI = 60L

    /** Ultimo istante in cui il tasto è tornato su "andata" (le 4:00 di oggi o di ieri). */
    fun ultimoReset(now: LocalDateTime): LocalDateTime {
        val oggi = now.toLocalDate().atTime(ORA_RESET)
        return if (now >= oggi) oggi else oggi.minusDays(1)
    }

    fun direzioneEffettiva(salvata: Direzione, cambiataIl: LocalDateTime?, now: LocalDateTime): Direzione {
        if (salvata == Direzione.ANDATA) return Direzione.ANDATA
        if (cambiataIl == null || cambiataIl < ultimoReset(now)) return Direzione.ANDATA
        return Direzione.RITORNO
    }

    /**
     * Una corsa resta visibile per tutto il suo minuto ed entra in finestra un'ora prima.
     * Si assume che non ci siano corse tra le 0:00 e l'1:00 (vero per A, B e 2U/).
     */
    fun visibile(t: LocalTime, now: LocalTime): Boolean =
        !now.isBefore(t.minusMinutes(FINESTRA_MINUTI)) && now.isBefore(t.plusMinutes(1))

    fun nonPassata(t: LocalTime, now: LocalTime): Boolean = now.isBefore(t.plusMinutes(1))

    fun contenuto(orari: Orari, direzione: Direzione, now: LocalDateTime): Contenuto {
        if (Festivi.isFestivo(now.toLocalDate())) return Contenuto.Festivo
        val ora = now.toLocalTime()
        val gruppi = orari.per(direzione)
        val righe = gruppi.mapNotNull { g ->
            val vis = g.orari.filter { visibile(it, ora) }
            if (vis.isEmpty()) null else Riga(g.fermata, g.linea, vis)
        }
        if (righe.isNotEmpty()) return Contenuto.Finestra(righe)
        val prossima = gruppi
            .mapNotNull { g -> g.orari.firstOrNull { nonPassata(it, ora) }?.let { Riga(g.fermata, g.linea, listOf(it)) } }
            .minByOrNull { it.orari.first() }
        return if (prossima != null) Contenuto.Prossima(prossima) else Contenuto.FineServizio
    }

    /**
     * Il prossimo istante in cui il widget cambia: una corsa passa, una corsa entra nella finestra,
     * scattano le 4:00 o la mezzanotte (cambio di giorno, per i festivi).
     */
    fun prossimoCambio(orari: Orari, now: LocalDateTime): LocalDateTime {
        val oggi = now.toLocalDate()
        val candidati = mutableListOf(
            oggi.plusDays(1).atStartOfDay(),
            ultimoReset(now).plusDays(1),
        )
        for (g in orari.andata + orari.ritorno) for (t in g.orari) {
            candidati += oggi.atTime(t).plusMinutes(1)
            candidati += oggi.atTime(t).minusMinutes(FINESTRA_MINUTI)
        }
        return candidati.filter { it > now }.min()
    }
}

object Festivi {
    private val fissi = setOf(
        MonthDay.of(1, 1), MonthDay.of(1, 6), MonthDay.of(4, 25), MonthDay.of(5, 1),
        MonthDay.of(6, 2), MonthDay.of(8, 15), MonthDay.of(11, 1), MonthDay.of(12, 8),
        MonthDay.of(12, 25), MonthDay.of(12, 26),
    )

    fun isFestivo(d: LocalDate): Boolean =
        d.dayOfWeek == DayOfWeek.SUNDAY || MonthDay.from(d) in fissi || d == pasquetta(d.year)

    /** Lunedì dopo Pasqua (algoritmo di Gauss/Meeus per il calendario gregoriano). */
    fun pasquetta(anno: Int): LocalDate {
        val a = anno % 19
        val b = anno / 100
        val c = anno % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val mese = (h + l - 7 * m + 114) / 31
        val giorno = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(anno, mese, giorno).plusDays(1)
    }
}
