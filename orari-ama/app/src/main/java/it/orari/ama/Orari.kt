package it.orari.ama

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.MonthDay
import java.time.format.TextStyle
import java.util.Locale

/** Logica pura del widget: niente Android qui, così si può testare sul PC. */

enum class Direzione { ANDATA, RITORNO }

/**
 * Le corse di una linea a una fermata, in ordine di orario. Le corse in [soloScolastiche]
 * (nota "S" nei PDF AMA) passano solo nei giorni di scuola.
 */
data class Gruppo(
    val fermata: String,
    val linea: String,
    val orari: List<LocalTime>,
    val soloScolastiche: Set<LocalTime> = emptySet(),
)

/** Giorni di lezione: dall'inizio alla fine delle lezioni, tolte le sospensioni (vacanze, ponti). */
data class CalendarioScolastico(
    val inizio: LocalDate,
    val fine: LocalDate,
    val sospensioni: List<ClosedRange<LocalDate>> = emptyList(),
) {
    fun isScolastico(d: LocalDate): Boolean =
        d in inizio..fine && !Festivi.isFestivo(d) && sospensioni.none { d in it }
}

data class Orari(
    val andata: List<Gruppo>,
    val ritorno: List<Gruppo>,
    val calendario: CalendarioScolastico? = null,
    /** I PDF AMA da cui sono stati trascritti questi orari (per accorgersi di quelli nuovi). */
    val fonti: List<FonteOrario> = emptyList(),
) {
    /** Le corse di quel giorno: fuori dal periodo scolastico spariscono quelle "solo scolastiche". */
    fun per(direzione: Direzione, giorno: LocalDate): List<Gruppo> {
        val gruppi = if (direzione == Direzione.ANDATA) andata else ritorno
        if (calendario?.isScolastico(giorno) == true) return gruppi
        return gruppi.mapNotNull { g ->
            val o = g.orari.filter { it !in g.soloScolastiche }
            if (o.isEmpty()) null else g.copy(orari = o)
        }
    }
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
        val gruppi = orari.per(direzione, now.toLocalDate())
        val righe = gruppi.mapNotNull { g ->
            val vis = g.orari.filter { visibile(it, ora) }
            if (vis.isEmpty()) null else Riga(g.fermata, g.linea, vis)
        }
        // Righe in ordine di partenza: in alto la linea che passa per prima.
        if (righe.isNotEmpty()) return Contenuto.Finestra(righe.sortedBy { it.orari.first() })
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

/** Perché il widget mostra le corse di un altro giorno invece di quelle di oggi. */
enum class Avviso { FESTIVO, CORSE_FINITE }

/**
 * Cosa mostra il widget: le corse di oggi, oppure un avviso. Con l'avviso, [prossimoGiorno] è il
 * prossimo giorno feriale, citato nel testo ("Prossime corse: domani · lunedì 7 dicembre").
 */
data class Vista(val avviso: Avviso?, val contenuto: Contenuto, val prossimoGiorno: LocalDate? = null)

object Giorni {
    private val italiano = Locale.ITALIAN

    /** Primo giorno feriale dopo [oggi] (salta domeniche e festivi). */
    fun prossimoFeriale(oggi: LocalDate): LocalDate {
        var d = oggi.plusDays(1)
        while (Festivi.isFestivo(d)) d = d.plusDays(1)
        return d
    }

    /** "Oggi · giovedì 3 dicembre", "Domani · lunedì 7 dicembre", oppure solo "Martedì 8 dicembre". */
    fun etichetta(giorno: LocalDate, oggi: LocalDate, breve: Boolean = false): String {
        val nome = giorno.dayOfWeek.getDisplayName(if (breve) TextStyle.SHORT else TextStyle.FULL, italiano)
        val mese = giorno.month.getDisplayName(if (breve) TextStyle.SHORT else TextStyle.FULL, italiano)
        val data = "$nome ${giorno.dayOfMonth} $mese"
        return when (giorno) {
            oggi -> "Oggi · $data"
            oggi.plusDays(1) -> "Domani · $data"
            else -> data.replaceFirstChar { it.uppercase() }
        }
    }
}

fun Regole.vista(orari: Orari, direzione: Direzione, now: LocalDateTime): Vista {
    val oggi = now.toLocalDate()
    if (Festivi.isFestivo(oggi)) return Vista(Avviso.FESTIVO, Contenuto.Festivo, Giorni.prossimoFeriale(oggi))
    val c = contenuto(orari, direzione, now)
    if (c == Contenuto.FineServizio) return Vista(Avviso.CORSE_FINITE, c, Giorni.prossimoFeriale(oggi))
    return Vista(null, c)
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
