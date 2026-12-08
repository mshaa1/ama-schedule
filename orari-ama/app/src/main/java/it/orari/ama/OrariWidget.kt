package it.orari.ama

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class OrariWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        aggiornaTutti(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AZIONE_INVERTI -> {
                val now = LocalDateTime.now()
                val attuale = Stato.direzione(context, now)
                val nuova = if (attuale == Direzione.ANDATA) Direzione.RITORNO else Direzione.ANDATA
                Stato.salva(context, nuova, now)
                aggiornaTutti(context)
            }
            AZIONE_AGGIORNA,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> aggiornaTutti(context)
            else -> super.onReceive(context, intent)
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        aggiornaTutti(context)
    }

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(intentAggiorna(context))
    }

    companion object {
        private const val AZIONE_INVERTI = "it.orari.ama.INVERTI"
        private const val AZIONE_AGGIORNA = "it.orari.ama.AGGIORNA"
        /** Sotto questa larghezza (circa 3 caselle) il badge mostra solo "A" invece di "Linea A". */
        private const val LARGHEZZA_COMPLETA_DP = 250f
        private val HM = DateTimeFormatter.ofPattern("H:mm")

        @Volatile private var cache: Orari? = null

        fun orari(context: Context): Orari = cache ?: caricaOrari(context).also { cache = it }

        private fun caricaOrari(context: Context): Orari {
            val json = JSONObject(context.assets.open("orari.json").bufferedReader().use { it.readText() })
            fun gruppi(nome: String) = json.getJSONArray(nome).let { arr ->
                (0 until arr.length()).map { i ->
                    val g = arr.getJSONObject(i)
                    Gruppo(
                        fermata = g.getString("fermata"),
                        linea = g.getString("linea"),
                        orari = orariDi(g.getJSONArray("orari")).sorted(),
                        soloScolastiche = g.optJSONArray("solo_scolastico")?.let { orariDi(it).toSet() } ?: emptySet(),
                    )
                }
            }
            val calendario = json.optJSONObject("calendario_scolastico")?.let { c ->
                val sosp = c.optJSONArray("sospensioni")
                CalendarioScolastico(
                    inizio = LocalDate.parse(c.getString("inizio")),
                    fine = LocalDate.parse(c.getString("fine")),
                    sospensioni = if (sosp == null) emptyList() else (0 until sosp.length()).map { i ->
                        val r = sosp.getJSONArray(i)
                        LocalDate.parse(r.getString(0))..LocalDate.parse(r.getString(1))
                    },
                )
            }
            val fonti = json.optJSONArray("fonti")?.let { arr ->
                (0 until arr.length()).map { i ->
                    val f = arr.getJSONObject(i)
                    AggiornamentiOrari.fonte(f.getString("linee"), f.getString("pdf"), f.getString("modello"))
                }
            } ?: emptyList()
            return Orari(gruppi("andata"), gruppi("ritorno"), calendario, fonti)
        }

        private fun orariDi(arr: org.json.JSONArray): List<LocalTime> =
            (0 until arr.length()).map { LocalTime.parse(arr.getString(it)) }

        fun aggiornaTutti(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, OrariWidget::class.java))
            if (ids.isEmpty()) return
            val now = LocalDateTime.now()
            val completa = costruisci(context, now, compatta = false)
            val compatta = costruisci(context, now, compatta = true)
            for (id in ids) {
                val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    // Il launcher sceglie la variante più grande che ci sta.
                    RemoteViews(mapOf(SizeF(0f, 0f) to compatta, SizeF(LARGHEZZA_COMPLETA_DP, 0f) to completa))
                } else {
                    val larghezza = manager.getAppWidgetOptions(id)
                        .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
                    if (larghezza >= LARGHEZZA_COMPLETA_DP) completa else compatta
                }
                manager.updateAppWidget(id, views)
            }
            programma(context, Regole.prossimoCambio(orari(context), now))
        }

        private val RIGHE = listOf(
            intArrayOf(R.id.riga0, R.id.linea0, R.id.fermata0, R.id.prima0, R.id.altre0),
            intArrayOf(R.id.riga1, R.id.linea1, R.id.fermata1, R.id.prima1, R.id.altre1),
            intArrayOf(R.id.riga2, R.id.linea2, R.id.fermata2, R.id.prima2, R.id.altre2),
        )

        private fun badge(linea: String) = when (linea.uppercase()) {
            "A" -> R.drawable.badge_a
            "B" -> R.drawable.badge_b
            else -> R.drawable.badge_2u
        }

        private fun costruisci(context: Context, now: LocalDateTime, compatta: Boolean): RemoteViews {
            val direzione = Stato.direzione(context, now)
            val views = RemoteViews(context.packageName, R.layout.widget)
            val andata = direzione == Direzione.ANDATA
            views.setTextViewText(R.id.titolo, if (andata) "Verso Università" else "Verso Corrado IV")

            val oggi = now.toLocalDate()
            views.setTextViewText(R.id.sopratitolo, Giorni.etichetta(oggi, oggi, breve = compatta))

            val vista = Regole.vista(orari(context), direzione, now)
            val righe = when (val c = vista.contenuto) {
                is Contenuto.Finestra -> c.righe
                is Contenuto.Prossima -> listOf(c.riga)
                Contenuto.FineServizio, Contenuto.Festivo -> emptyList()
            }
            val (titoloAvviso, testoAvviso) = when (vista.avviso) {
                Avviso.FESTIVO -> "Oggi è festivo" to "Non ci sono orari caricati"
                Avviso.CORSE_FINITE -> "Corse di oggi finite" to null
                null -> null to null
            }
            val prossime = vista.prossimoGiorno?.let { "Prossime corse: " + Giorni.etichetta(it, oggi, breve = compatta).replaceFirstChar { c -> c.lowercase() } }
            views.setViewVisibility(R.id.messaggio, if (titoloAvviso == null) View.GONE else View.VISIBLE)
            views.setTextViewText(R.id.messaggio_titolo, titoloAvviso ?: "")
            views.setTextViewText(R.id.messaggio_testo, listOfNotNull(testoAvviso, prossime).joinToString("\n"))

            RIGHE.forEachIndexed { i, ids ->
                val r = righe.getOrNull(i)
                views.setViewVisibility(ids[0], if (r == null) View.GONE else View.VISIBLE)
                if (r != null) {
                    views.setTextViewText(ids[1], if (compatta) r.linea else "Linea ${r.linea}")
                    views.setInt(ids[1], "setBackgroundResource", badge(r.linea))
                    views.setTextViewText(ids[2], r.fermata)
                    views.setTextViewText(ids[3], r.orari.first().format(HM))
                    val dopo = r.orari.drop(1)
                    views.setTextViewText(ids[4], if (dopo.isEmpty()) "" else "poi " + dopo.joinToString("  ") { it.format(HM) })
                }
            }

            val inverti = PendingIntent.getBroadcast(
                context, 1,
                Intent(context, OrariWidget::class.java).setAction(AZIONE_INVERTI),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.inverti, inverti)

            // Tocco sul resto del widget: apre l'app. Il tasto ⇄ ha il suo click e non lo attiva.
            val apri = PendingIntent.getActivity(
                context, 3,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.root, apri)
            return views
        }

        private fun intentAggiorna(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 2,
            Intent(context, OrariWidget::class.java).setAction(AZIONE_AGGIORNA),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /** Allarme RTC (non sveglia il telefono): a schermo spento scatta alla riaccensione. */
        private fun programma(context: Context, quando: LocalDateTime) {
            val am = context.getSystemService(AlarmManager::class.java)
            val millis = quando.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val pi = intentAggiorna(context)
            val esatto = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            if (esatto) am.setExact(AlarmManager.RTC, millis, pi)
            else am.setWindow(AlarmManager.RTC, millis, 60_000L, pi)
        }
    }
}

/** Direzione scelta col tasto ⇄, salvata con l'istante in cui è stata cambiata. */
object Stato {
    private const val FILE = "stato"

    fun direzione(context: Context, now: LocalDateTime): Direzione {
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val salvata = runCatching { Direzione.valueOf(p.getString("direzione", null) ?: "") }
            .getOrDefault(Direzione.ANDATA)
        val quando = p.getString("cambiata_il", null)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
        return Regole.direzioneEffettiva(salvata, quando, now)
    }

    fun salva(context: Context, direzione: Direzione, now: LocalDateTime) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("direzione", direzione.name)
            .putString("cambiata_il", now.toString())
            .apply()
    }
}
