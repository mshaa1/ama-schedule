package it.orari.ama

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDateTime

/**
 * Controlla sul sito AMA (API WordPress, elenco dei PDF caricati) se ci sono orari più recenti di
 * quelli trascritti nell'app, e ricorda l'esito per mostrarlo nella sezione Orari.
 */
object AggiornamentiRepo {
    private const val URL_PDF =
        "https://www.ama.laquila.it/wp-json/wp/v2/media?mime_type=application/pdf&per_page=100&orderby=date&_fields=date,source_url"
    private const val PREFS = "aggiornamenti_orari"
    private const val SCADENZA_ORE = 12L

    fun vecchio(context: Context): Boolean {
        val u = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("controllato", 0L)
        return Instant.ofEpochMilli(u).isBefore(Instant.now().minusSeconds(SCADENZA_ORE * 3600))
    }

    /** Scarica l'elenco dei PDF e salva gli orari nuovi trovati; da chiamare fuori dal thread principale. */
    fun controlla(context: Context): List<NuovoOrario> {
        val conn = URL(URL_PDF).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", "AMA-Schedule (app Android personale)")
        conn.setRequestProperty("Accept", "application/json")
        val testo = try {
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            conn.inputStream.use { it.readBytes() }.also { check(it.size < 2_000_000) }.decodeToString()
        } finally {
            conn.disconnect()
        }
        val arr = JSONArray(testo)
        val pdf = (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val url = o.optString("source_url").takeIf { it.startsWith("https://") } ?: return@mapNotNull null
            val data = runCatching { LocalDateTime.parse(o.getString("date")) }.getOrNull() ?: return@mapNotNull null
            PdfAma(data, url)
        }
        val nuovi = AggiornamentiOrari.nuovi(OrariWidget.orari(context).fonti, pdf)
        val salvati = JSONArray()
        nuovi.forEach {
            salvati.put(JSONObject().put("linee", it.linee).put("pdf", it.pdf).put("url", it.url).put("caricato", it.caricato.toString()))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("nuovi", salvati.toString())
            .putLong("controllato", System.currentTimeMillis())
            .apply()
        return nuovi
    }

    /** Gli orari nuovi trovati all'ultimo controllo, tolti quelli che hai nascosto. */
    fun salvati(context: Context): List<NuovoOrario> {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val nascosti = p.getStringSet("nascosti", emptySet()) ?: emptySet()
        val arr = runCatching { JSONArray(p.getString("nuovi", "[]")) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            runCatching {
                NuovoOrario(o.getString("linee"), o.getString("pdf"), o.getString("url"), LocalDateTime.parse(o.getString("caricato")))
            }.getOrNull()
        }.filter { it.pdf !in nascosti }
    }

    fun nascondi(context: Context, n: NuovoOrario) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val nascosti = (p.getStringSet("nascosti", emptySet()) ?: emptySet()) + n.pdf
        p.edit().putStringSet("nascosti", nascosti).apply()
    }
}
