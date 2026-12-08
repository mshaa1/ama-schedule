package it.orari.ama

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class AggiornamentiOrariTest {
    private val fonti = listOf(
        AggiornamentiOrari.fonte("A", "Orario-A_08102026.pdf", "^orario-?a_\\d"),
        AggiornamentiOrari.fonte("2U/ e 2UT", "orario2U_02112026.pdf", "^orario-?2u_\\d"),
    )
    private fun pdf(giorno: Int, mese: Int, nome: String) =
        PdfAma(LocalDateTime.of(2026, mese, giorno, 9, 0), "https://www.ama.laquila.it/wp-content/uploads/2026/$mese/$nome")

    @Test fun nessunaNovitaSeIlPiuRecenteEQuelloUsato() {
        val sito = listOf(
            pdf(7, 10, "Orario-A_08102026.pdf"),
            pdf(11, 11, "orario2U_02112026.pdf"),
            pdf(1, 10, "Orario-2UF-M2UF_01102026.pdf"), // festivo: non deve essere scambiato per la 2U
            pdf(5, 12, "Orario-9_01122026.pdf"),
        )
        assertTrue(AggiornamentiOrari.nuovi(fonti, sito).isEmpty())
    }

    @Test fun segnalaUnPdfPiuRecente() {
        val sito = listOf(
            pdf(7, 10, "Orario-A_08102026.pdf"),
            pdf(10, 12, "Orario-A_14122026.pdf"),
            pdf(11, 11, "orario2U_02112026.pdf"),
        )
        val n = AggiornamentiOrari.nuovi(fonti, sito)
        assertEquals(1, n.size)
        assertEquals("A", n[0].linee)
        assertEquals("Orario-A_14122026.pdf", n[0].pdf)
    }

    @Test fun nomeConMaiuscoleDiverseEStessoFile() {
        val sito = listOf(pdf(11, 11, "Orario-2U_20122026.pdf"), pdf(1, 11, "ORARIO2U_02112026.pdf"))
        assertEquals(listOf("Orario-2U_20122026.pdf"), AggiornamentiOrari.nuovi(fonti, sito).map { it.pdf })
    }

    @Test fun nessunPdfDellaLineaNellaFinestra() {
        assertTrue(AggiornamentiOrari.nuovi(fonti, listOf(pdf(5, 12, "Orario-9_01122026.pdf"))).isEmpty())
    }
}
