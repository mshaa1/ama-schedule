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

    @Test fun vistaOggiQuandoCiSonoCorse() {
        val v = Regole.vista(orari, Direzione.ANDATA, alle("08:50"))
        assertEquals(null, v.avviso)
        assertTrue(v.contenuto is Contenuto.Finestra)
    }

    @Test fun vistaCorseFinite() {
        val v = Regole.vista(orari, Direzione.ANDATA, alle("22:00"))
        assertEquals(Avviso.CORSE_FINITE, v.avviso)
        assertEquals(LocalDate.of(2026, 12, 4), v.prossimoGiorno)
    }

    @Test fun vistaSabatoSeraSaltaLaDomenica() {
        val v = Regole.vista(orari, Direzione.ANDATA, LocalDateTime.of(2026, 12, 5, 22, 0))
        assertEquals(LocalDate.of(2026, 12, 7), v.prossimoGiorno)
    }

    @Test fun vistaFestivo() {
        val v = Regole.vista(orari, Direzione.ANDATA, LocalDateTime.of(2026, 12, 6, 10, 0))
        assertEquals(Avviso.FESTIVO, v.avviso)
        assertEquals(LocalDate.of(2026, 12, 7), v.prossimoGiorno)
        // 8 dicembre festivo: da lunedì 7 si salta a mercoledì 9
        assertEquals(LocalDate.of(2026, 12, 9), Giorni.prossimoFeriale(LocalDate.of(2026, 12, 7)))
    }

    @Test fun etichetteDelGiorno() {
        assertEquals("Oggi · giovedì 3 dicembre", Giorni.etichetta(giovedi, giovedi))
        assertEquals("Domani · lunedì 7 dicembre", Giorni.etichetta(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 6)))
        assertEquals("Lunedì 7 dicembre", Giorni.etichetta(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 5)))
    }

    @Test fun corseScolasticheSoloNeiGiorniDiLezione() {
        val cal = CalendarioScolastico(
            LocalDate.of(2026, 9, 16), LocalDate.of(2027, 6, 9),
            listOf(LocalDate.of(2026, 12, 7)..LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 23)..LocalDate.of(2027, 1, 6)),
        )
        val o = Orari(
            andata = emptyList(),
            ritorno = listOf(Gruppo("Università", "2UT", listOf(t("12:55"), t("13:28")), setOf(t("12:55")))),
            calendario = cal,
        )
        assertEquals(listOf(t("12:55"), t("13:28")), o.per(Direzione.RITORNO, giovedi).single().orari)
        assertEquals(listOf(t("13:28")), o.per(Direzione.RITORNO, LocalDate.of(2026, 12, 7)).single().orari)  // ponte
        assertEquals(listOf(t("13:28")), o.per(Direzione.RITORNO, LocalDate.of(2026, 12, 28)).single().orari) // Natale
        assertEquals(listOf(t("13:28")), o.per(Direzione.RITORNO, LocalDate.of(2027, 7, 1)).single().orari)   // estate
        // giorno scolastico alle 12:30: nella finestra ci sono la 12:55 (scolastica) e la 13:28
        val c = Regole.contenuto(o, Direzione.RITORNO, alle("12:30")) as Contenuto.Finestra
        assertEquals(listOf(t("12:55"), t("13:28")), c.righe.single().orari)
    }

    @Test fun righeInOrdineDiPartenza() {
        // alle 8:40 la B (8:47) parte prima della 2U/ (8:53), anche se nel file viene dopo
        val c = Regole.contenuto(orari, Direzione.ANDATA, alle("08:40")) as Contenuto.Finestra
        assertEquals(listOf("B", "2U/"), c.righe.map { it.linea })
    }
}
