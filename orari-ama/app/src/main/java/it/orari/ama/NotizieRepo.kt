package it.orari.ama

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Scarica il feed RSS di AMA e lo tiene in una copia locale (il file XML così com'è), così le notizie
 * si leggono anche senza rete. Un lavoro in background lo aggiorna una volta al giorno.
 */
object NotizieRepo {
    private const val FILE = "notizie.xml"
    private const val PREFS = "notizie"
    private const val LAVORO = "notizie-giornaliere"
    /** Aprendo l'app, se la copia è più vecchia di così la si riscarica. */
    private const val SCADENZA_ORE = 6L

    fun pianifica(context: Context) {
        val richiesta = PeriodicWorkRequestBuilder<NotizieWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(LAVORO, ExistingPeriodicWorkPolicy.KEEP, richiesta)
    }

    fun locali(context: Context): List<Notizia>? {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return null
        return runCatching { f.inputStream().use { FeedAma.leggi(it) } }.getOrNull()
    }

    fun ultimoAggiornamento(context: Context): Instant? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("aggiornate", 0L)
            .takeIf { it > 0 }?.let { Instant.ofEpochMilli(it) }

    fun vecchie(context: Context): Boolean {
        val u = ultimoAggiornamento(context) ?: return true
        return u.isBefore(Instant.now().minusSeconds(SCADENZA_ORE * 3600))
    }

    /** Scarica il feed; da chiamare fuori dal thread principale. Lancia un'eccezione se fallisce. */
    fun scarica(context: Context): List<Notizia> {
        val conn = URL(FeedAma.URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", "AMA-Schedule (app Android personale)")
        try {
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            val byte = conn.inputStream.use { it.readBytes() }
            check(byte.size < 2_000_000) { "feed troppo grande" }
            val notizie = byte.inputStream().use { FeedAma.leggi(it) }
            val tmp = File(context.filesDir, "$FILE.tmp")
            tmp.writeBytes(byte)
            tmp.renameTo(File(context.filesDir, FILE))
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong("aggiornate", System.currentTimeMillis()).apply()
            return notizie
        } finally {
            conn.disconnect()
        }
    }

    /** Data dell'ultima notizia già vista nella sezione Notizie (per il pallino "nuove"). */
    fun ultimaVista(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("ultima_vista", 0L)

    fun segnaViste(context: Context, notizie: List<Notizia>) {
        val piuRecente = notizie.maxOfOrNull { it.data.toInstant().toEpochMilli() } ?: return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("ultima_vista", piuRecente).apply()
    }
}

/** Lavoro giornaliero: scarica le notizie e controlla se AMA ha pubblicato orari nuovi. */
class NotizieWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val notizie = runCatching { NotizieRepo.scarica(applicationContext) }
        val orari = runCatching { AggiornamentiRepo.controlla(applicationContext) }
        return if (notizie.isFailure && orari.isFailure) Result.retry() else Result.success()
    }
}
