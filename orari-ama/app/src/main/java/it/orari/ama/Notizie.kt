package it.orari.ama

import java.io.InputStream
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** Logica pura delle notizie AMA (feed RSS del sito): niente Android qui, così si può testare sul PC. */

enum class TipoNotizia { SCIOPERO, SERVIZIO, AVVISO }

data class Notizia(
    val titolo: String,
    val link: String,
    val data: ZonedDateTime,
    val estratto: String,
    val tipo: TipoNotizia,
) {
    /** Scioperi e modifiche al servizio: quelle che contano per chi prende l'autobus. */
    val importante: Boolean get() = tipo != TipoNotizia.AVVISO
}

object FeedAma {
    const val URL = "https://www.ama.laquila.it/feed/"

    fun leggi(xml: InputStream): List<Notizia> {
        val f = DocumentBuilderFactory.newInstance()
        // Nessuna entità esterna né DTD: il feed è dato non fidato.
        runCatching { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { f.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { f.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        f.isExpandEntityReferences = false
        val doc = f.newDocumentBuilder().parse(xml)
        val items = doc.getElementsByTagName("item")
        return (0 until items.length).mapNotNull { i ->
            val it = items.item(i) as Element
            val titolo = testoDi(it, "title") ?: return@mapNotNull null
            val link = testoDi(it, "link")?.takeIf { l -> l.startsWith("https://") || l.startsWith("http://") }
                ?: return@mapNotNull null
            val data = testoDi(it, "pubDate")?.let { d ->
                runCatching { ZonedDateTime.parse(d.trim(), DateTimeFormatter.RFC_1123_DATE_TIME) }.getOrNull()
            } ?: return@mapNotNull null
            val estratto = estratto(testoDi(it, "description") ?: "")
            val t = pulisci(titolo)
            Notizia(titoloLeggibile(t), link.trim(), data, titoloLeggibile(estratto), tipo(t, estratto))
        }.sortedByDescending { it.data }
    }

    private fun testoDi(e: Element, tag: String): String? {
        val n = e.getElementsByTagName(tag)
        return if (n.length == 0) null else n.item(0).textContent
    }

    /** Il primo paragrafo della descrizione, senza HTML e senza la coda "L'articolo … proviene da …". */
    fun estratto(html: String): String {
        val primo = html.substringBefore("L'articolo <a").substringBefore("L&#8217;articolo")
        return pulisci(primo).removeSuffix("...").trim().let { if (it.isEmpty()) it else "$it…" }
    }

    /** Toglie i tag HTML, decodifica le entità e compatta gli spazi. */
    fun pulisci(html: String): String {
        val senzaTag = html.replace(Regex("<[^>]*>"), " ")
        val decodificato = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);").replace(senzaTag) { m ->
            val e = m.groupValues[1]
            when {
                e.startsWith("#x") -> e.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value
                e.startsWith("#") -> e.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value
                else -> ENTITA[e] ?: m.value
            }
        }
        return decodificato.replace(' ', ' ').replace(Regex("\\s+"), " ").trim()
    }

    private val ENTITA = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "rsquo" to "’", "lsquo" to "‘", "ldquo" to "“", "rdquo" to "”", "ndash" to "–", "mdash" to "—",
        "hellip" to "…", "egrave" to "è", "agrave" to "à", "ograve" to "ò", "ugrave" to "ù", "igrave" to "ì",
        "eacute" to "é",
    )

    /** Titoli e testi AMA sono spesso TUTTI MAIUSCOLI: li riporta in minuscolo con l'iniziale maiuscola. */
    fun titoloLeggibile(t: String): String {
        val lettere = t.filter { it.isLetter() }
        if (lettere.isEmpty() || lettere.count { it.isUpperCase() } < lettere.length * 0.8) return t
        val parole = t.split(" ").map { p ->
            val nuda = p.trim { !it.isLetterOrDigit() && it != '.' }
            if (nuda.uppercase() in SIGLE) p else p.lowercase()
        }
        return parole.joinToString(" ").replaceFirstChar { it.uppercase() }
    }

    private val SIGLE = setOf("AMA", "A.M.A.", "SPA", "S.P.A.", "CGIL", "CISL", "UIL", "FILT", "USB", "COBAS", "TPL", "UGL", "FAISA")

    fun tipo(titolo: String, testo: String): TipoNotizia {
        val s = "$titolo $testo".lowercase()
        return when {
            "sciopero" in s || "scioperi" in s -> TipoNotizia.SCIOPERO
            listOf("servizio", "orari", "corse", "corsa", "linea", "linee", "navetta", "fermata", "percorso", "deviazion")
                .any { it in s } &&
                listOf("indagine di mercato", "procedura negoziata", "appalto", "concorso", "abbonament", "rimborso", "uffici amministrativi").none { it in s } ->
                TipoNotizia.SERVIZIO
            else -> TipoNotizia.AVVISO
        }
    }
}
