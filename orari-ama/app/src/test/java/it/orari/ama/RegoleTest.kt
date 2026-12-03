package it.orari.ama

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class RegoleTest {
    private fun t(s: String) = LocalTime.parse(s)
    private val giovedi = LocalDate.of(2026, 12, 3)
    private fun alle(s: String) = giovedi.atTime(t(s))

    private val orari = Orari(
        andata = listOf(
            Gruppo("Stazione", "2U/", listOf(t("08:53"), t("09:54"))),
            Gruppo("Corrado IV", "B", listOf(t("08:47"), t("09:37"))),
        ),
        ritorno = listOf(Gruppo("Università", "A", listOf(t("13:40"), t("14:30")))),
    )

    @Test fun finestraDiUnOra() {
        val c = Regole.contenuto(orari, Direzione.ANDATA, alle("08:50")) as Contenuto.Finestra
        assertEquals(listOf(t("08:53")), c.righe[0].orari)
        assertEquals(listOf(t("09:37")), c.righe[1].orari)
    }

    @Test fun corsaVisibileFinoAFineMinuto() {
        assertTrue(Regole.visibile(t("08:53"), t("08:53:59")))
        assertFalse(Regole.visibile(t("08:53"), t("08:54")))
        assertTrue(Regole.visibile(t("09:53"), t("08:53")))
    }

    @Test fun prossimaQuandoFinestraVuota() {
        val c = Regole.contenuto(orari, Direzione.RITORNO, alle("10:00")) as Contenuto.Prossima
        assertEquals(t("13:40"), c.riga.orari.first())
        assertEquals(Contenuto.FineServizio, Regole.contenuto(orari, Direzione.RITORNO, alle("15:00")))
    }

    @Test fun prossimoCambioQuandoPassaOEntraUnaCorsa() {
        // alle 8:50 il primo cambio è la 8:53 che sparisce alle 8:54 (e la 9:54 che entra nell'ora)
        assertEquals(alle("08:54"), Regole.prossimoCambio(orari, alle("08:50")))
        // alle 8:55 il prossimo cambio è la 9:37 che sparisce alle 9:38
        assertEquals(alle("09:38"), Regole.prossimoCambio(orari, alle("08:55")))
        // a fine giornata: mezzanotte
        assertEquals(giovedi.plusDays(1).atStartOfDay(), Regole.prossimoCambio(orari, alle("22:00")))
    }

    @Test fun tastoTornaSuAndataAlle4() {
        val cambiata = alle("13:00")
        assertEquals(Direzione.RITORNO, Regole.direzioneEffettiva(Direzione.RITORNO, cambiata, alle("23:00")))
        assertEquals(Direzione.RITORNO, Regole.direzioneEffettiva(Direzione.RITORNO, cambiata, giovedi.plusDays(1).atTime(3, 59)))
        assertEquals(Direzione.ANDATA, Regole.direzioneEffettiva(Direzione.RITORNO, cambiata, giovedi.plusDays(1).atTime(4, 0)))
        // invertito alle 2 di notte: vale fino alle 4 dello stesso giorno
        val notte = alle("02:00")
        assertEquals(Direzione.RITORNO, Regole.direzioneEffettiva(Direzione.RITORNO, notte, alle("03:00")))
        assertEquals(Direzione.ANDATA, Regole.direzioneEffettiva(Direzione.RITORNO, notte, alle("04:30")))
    }

    @Test fun festivi() {
        assertTrue(Festivi.isFestivo(LocalDate.of(2026, 12, 6)))   // domenica
        assertTrue(Festivi.isFestivo(LocalDate.of(2026, 12, 8)))   // Immacolata
        assertTrue(Festivi.isFestivo(LocalDate.of(2027, 3, 29)))   // Pasquetta 2027
        assertEquals(LocalDate.of(2026, 4, 6), Festivi.pasquetta(2026))
        assertFalse(Festivi.isFestivo(giovedi))
        assertFalse(Festivi.isFestivo(LocalDate.of(2026, 12, 5)))  // sabato: feriale
        assertEquals(Contenuto.Festivo, Regole.contenuto(orari, Direzione.ANDATA, LocalDateTime.of(2026, 12, 6, 9, 0)))
    }
}
