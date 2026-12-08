package it.orari.ama

import java.time.LocalDateTime

/**
 * Controllo dei nuovi orari: l'app sa da quali PDF AMA sono stati trascritti i suoi orari ([FonteOrario]).
 * Se sul sito AMA compare un PDF più recente per le stesse linee, gli orari dell'app potrebbero essere
 * vecchi. Logica pura: niente Android qui, così si può testare sul PC.
 */

/** Un PDF da cui sono stati trascritti gli orari, e come riconoscere le sue versioni successive. */
data class FonteOrario(val linee: String, val pdf: String, val modello: Regex)

/** Un PDF caricato sul sito AMA (dall'API WordPress /wp/v2/media). */
data class PdfAma(val caricato: LocalDateTime, val url: String) {
    val nome: String get() = url.substringAfterLast('/')
}

data class NuovoOrario(val linee: String, val pdf: String, val url: String, val caricato: LocalDateTime)

object AggiornamentiOrari {
    fun fonte(linee: String, pdf: String, modello: String) =
        FonteOrario(linee, pdf, Regex(modello, RegexOption.IGNORE_CASE))

    /**
     * Per ogni fonte, il PDF più recente con lo stesso schema di nome. Se è diverso da quello usato
     * per l'app, è un orario nuovo.
     */
    fun nuovi(fonti: List<FonteOrario>, pdf: List<PdfAma>): List<NuovoOrario> = fonti.mapNotNull { f ->
        val ultimo = pdf.filter { f.modello.containsMatchIn(it.nome) }.maxByOrNull { it.caricato }
            ?: return@mapNotNull null
        if (ultimo.nome.equals(f.pdf, ignoreCase = true)) null
        else NuovoOrario(f.linee, ultimo.nome, ultimo.url, ultimo.caricato)
    }
}
