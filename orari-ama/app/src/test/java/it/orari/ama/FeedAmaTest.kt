package it.orari.ama

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedAmaTest {
    private val feed = """
        <?xml version="1.0" encoding="UTF-8"?>
        <rss version="2.0"><channel><title>AMA</title>
        <item>
          <title>MODIFICHE SERVIZIO PER IL GIORNO 24/11/2026</title>
          <link>https://www.ama.laquila.it/modifiche-servizio/</link>
          <pubDate>Mon, 23 Nov 2026 12:14:50 +0000</pubDate>
          <category><![CDATA[Viabilità]]></category>
          <description><![CDATA[<p>SI COMUNICA CHE LA CORSA DELLA LINEA 3 &#8211; DAL TERMINALBUS ... </p>
          <p>L'articolo <a href="https://www.ama.laquila.it/x/">X</a> proviene da <a href="https://www.ama.laquila.it">AMA SpA L&#039;AQUILA</a>.</p>]]></description>
        </item>
        <item>
          <title>Trasporto Pubblico Locale &#8211; Sciopero Generale del 20 novembre 2026</title>
          <link>https://www.ama.laquila.it/sciopero/</link>
          <pubDate>Fri, 13 Nov 2026 12:06:13 +0000</pubDate>
          <description><![CDATA[<p>AMA SpA informa che la FILT CGIL ha aderito allo Sciopero Generale&#160;... </p>]]></description>
        </item>
        <item>
          <title>AVVISO DI INDAGINE DI MERCATO PER LA FORNITURA DI PNEUMATICI</title>
          <link>https://www.ama.laquila.it/avviso/</link>
          <pubDate>Thu, 26 Nov 2026 08:52:16 +0000</pubDate>
          <description><![CDATA[<p>A.M.A. S.p.A. intende acquisire manifestazioni di interesse per il servizio ... </p>]]></description>
        </item>
        <item>
          <title>Link non web</title>
          <link>javascript:alert(1)</link>
          <pubDate>Thu, 26 Nov 2026 08:52:16 +0000</pubDate>
        </item>
        </channel></rss>
    """.trimIndent()

    private fun leggi() = FeedAma.leggi(feed.byteInputStream())

    @Test fun leggeLeNotizieInOrdineDiData() {
        val n = leggi()
        assertEquals(3, n.size) // il link non web è scartato
        assertEquals(listOf("/avviso/", "/modifiche-servizio/", "/sciopero/"), n.map { it.link.removePrefix("https://www.ama.laquila.it") })
    }

    @Test fun classificaLeNotizie() {
        val n = leggi().associateBy { it.link.substringAfterLast(".it") }
        assertEquals(TipoNotizia.SERVIZIO, n["/modifiche-servizio/"]!!.tipo)
        assertEquals(TipoNotizia.SCIOPERO, n["/sciopero/"]!!.tipo)
        assertEquals(TipoNotizia.AVVISO, n["/avviso/"]!!.tipo) // "servizio" compare, ma è una gara
        assertFalse(n["/avviso/"]!!.importante)
    }

    @Test fun ripulisceTitoloEdEstratto() {
        val n = leggi().associateBy { it.link.substringAfterLast(".it") }
        assertEquals("Modifiche servizio per il giorno 24/11/2026", n["/modifiche-servizio/"]!!.titolo)
        assertEquals("Trasporto Pubblico Locale – Sciopero Generale del 20 novembre 2026", n["/sciopero/"]!!.titolo)
        val e = n["/modifiche-servizio/"]!!.estratto
        assertTrue(e, e.startsWith("Si comunica che la corsa della linea 3 – dal terminalbus"))
        assertFalse(e, "proviene da" in e)
        assertTrue(n["/sciopero/"]!!.estratto.contains("FILT CGIL"))
    }

    @Test fun titoliMaiuscoliConSigle() {
        assertEquals("Sciopero FILT CGIL del 20/11", FeedAma.titoloLeggibile("SCIOPERO FILT CGIL DEL 20/11"))
        assertEquals("Già leggibile", FeedAma.titoloLeggibile("Già leggibile"))
    }
}
