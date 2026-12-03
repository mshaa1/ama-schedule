package it.orari.ama

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Tutti gli orari della giornata, filtrati per andata o ritorno. */
class MainActivity : Activity() {
    private val hm = DateTimeFormatter.ofPattern("H:mm")
    private val italiano = Locale.ITALIAN
    private lateinit var direzione: Direzione
    private val handler = Handler(Looper.getMainLooper())

    /** Ridisegna ogni 30 secondi mentre la schermata è aperta ("tra X min", corse passate). */
    private val tick = object : Runnable {
        override fun run() {
            mostra(direzione)
            handler.postDelayed(this, 30_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        direzione = Stato.direzione(this, LocalDateTime.now())
        findViewById<TextView>(R.id.tab_andata).setOnClickListener { mostra(Direzione.ANDATA) }
        findViewById<TextView>(R.id.tab_ritorno).setOnClickListener { mostra(Direzione.RITORNO) }
        OrariWidget.aggiornaTutti(this)
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    private fun dp(v: Int) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun mostra(d: Direzione) {
        direzione = d
        val now = LocalDateTime.now()
        val oggi = now.toLocalDate()
        val festivo = Festivi.isFestivo(oggi)
        val giorno = oggi.dayOfWeek.getDisplayName(TextStyle.FULL, italiano).replaceFirstChar { c -> c.uppercase() }
        val mese = oggi.month.getDisplayName(TextStyle.FULL, italiano)
        findViewById<TextView>(R.id.oggi).text =
            "$giorno ${oggi.dayOfMonth} $mese · " + if (festivo) "festivo" else "orario feriale"

        listOf(R.id.tab_andata to Direzione.ANDATA, R.id.tab_ritorno to Direzione.RITORNO).forEach { (id, dir) ->
            findViewById<TextView>(id).apply {
                val sel = dir == d
                setBackgroundResource(if (sel) R.drawable.segmento_attivo else 0)
                setTextColor(getColor(if (sel) R.color.testo_su_accento else R.color.testo_secondario))
                text = if (dir == Direzione.ANDATA) "Andata · Università" else "Ritorno · Corrado IV"
            }
        }

        val elenco = findViewById<LinearLayout>(R.id.elenco)
        elenco.removeAllViews()
        val gruppi = OrariWidget.orari(this).per(d)
        val ora = now.toLocalTime()

        // Prossime partenze: la prima corsa di ogni linea, in ordine di orario.
        elenco.addView(sezione("Prossime partenze"))
        val prossime = if (festivo) emptyList() else gruppi.mapNotNull { g ->
            g.orari.firstOrNull { t -> Regole.nonPassata(t, ora) }?.let { t -> g to t }
        }.sortedBy { (_, t) -> t }
        val cardProssime = card()
        when {
            festivo -> cardProssime.addView(
                testo("Oggi è festivo: sotto trovi gli orari feriali (lun–sab).", 15f, R.color.testo_secondario)
            )
            prossime.isEmpty() -> cardProssime.addView(testo("Nessuna corsa fino a domani.", 15f, R.color.testo_secondario))
            else -> prossime.forEachIndexed { i, (g, t) -> cardProssime.addView(rigaProssima(g, t, ora, primo = i == 0)) }
        }
        elenco.addView(cardProssime)

        // Tutti gli orari: una card per linea, con le corse a griglia.
        elenco.addView(sezione("Tutti gli orari"))
        for (g in gruppi) {
            val c = card()
            c.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(badge(g.linea))
                addView(testo(g.fermata, 16f, R.color.testo).apply {
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(dp(10), 0, 0, 0)
                })
            })
            val prossima = if (festivo) null else g.orari.firstOrNull { t -> Regole.nonPassata(t, ora) }
            c.addView(griglia(g.orari, prossima, ora, festivo))
            elenco.addView(c)
        }

        elenco.addView(testo(
            "Orari feriali AMA (lun–sab). Per la 2U/ sono gli orari di partenza dalla Stazione: " +
                "alle fermate successive passa qualche minuto dopo.",
            12f, R.color.testo_secondario,
        ).apply { setPadding(dp(4), dp(20), dp(4), 0) })
    }

    private fun sezione(titolo: String) = testo(titolo.uppercase(italiano), 12f, R.color.accento).apply {
        setTypeface(typeface, Typeface.BOLD)
        letterSpacing = 0.08f
        setPadding(dp(4), dp(24), 0, dp(10))
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundResource(R.drawable.card)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(10) }
    }

    private fun badge(linea: String) = TextView(this).apply {
        text = "Linea $linea"
        setTextColor(getColor(android.R.color.white))
        setTypeface(typeface, Typeface.BOLD)
        textSize = 13f
        setBackgroundResource(
            when (linea.uppercase()) {
                "A" -> R.drawable.badge_a
                "B" -> R.drawable.badge_b
                else -> R.drawable.badge_2u
            }
        )
        setPadding(dp(10), dp(3), dp(10), dp(3))
    }

    private fun rigaProssima(g: Gruppo, t: LocalTime, ora: LocalTime, primo: Boolean) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, if (primo) 0 else dp(14), 0, 0)
        addView(badge(g.linea))
        addView(testo(g.fermata, 15f, R.color.testo_secondario).apply {
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
            setPadding(dp(10), 0, dp(8), 0)
            maxLines = 1
        })
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            addView(testo(t.format(hm), 22f, R.color.testo).apply {
                setTypeface(typeface, Typeface.BOLD)
                fontFeatureSettings = "tnum"
            })
            addView(testo(traQuanto(t, ora), 12f, R.color.accento))
        })
    }

    private fun traQuanto(t: LocalTime, ora: LocalTime): String {
        val min = Duration.between(ora.withSecond(0).withNano(0), t).toMinutes()
        return when {
            min <= 0 -> "ora"
            min < 60 -> "tra $min min"
            else -> "tra ${min / 60} h ${min % 60} min"
        }
    }

    private fun griglia(orari: List<LocalTime>, prossima: LocalTime?, ora: LocalTime, festivo: Boolean) =
        GridLayout(this).apply {
            columnCount = 5
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) }
            for (t in orari) {
                val passata = !festivo && !Regole.nonPassata(t, ora)
                addView(TextView(this@MainActivity).apply {
                    text = t.format(hm)
                    gravity = Gravity.CENTER
                    textSize = 15f
                    fontFeatureSettings = "tnum"
                    when {
                        t == prossima -> {
                            setBackgroundResource(R.drawable.chip_next)
                            setTextColor(getColor(R.color.testo_su_accento))
                            setTypeface(typeface, Typeface.BOLD)
                        }
                        passata -> {
                            setTextColor(getColor(R.color.testo_secondario))
                            alpha = 0.5f
                        }
                        else -> {
                            setBackgroundResource(R.drawable.chip_bg)
                            setTextColor(getColor(R.color.testo))
                        }
                    }
                    setPadding(0, dp(8), 0, dp(8))
                    layoutParams = GridLayout.LayoutParams(
                        GridLayout.spec(GridLayout.UNDEFINED),
                        GridLayout.spec(GridLayout.UNDEFINED, 1f),
                    ).apply {
                        width = 0
                        setMargins(dp(3), dp(3), dp(3), dp(3))
                    }
                })
            }
        }

    private fun testo(s: String, size: Float, coloreId: Int) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(getColor(coloreId))
    }
}
