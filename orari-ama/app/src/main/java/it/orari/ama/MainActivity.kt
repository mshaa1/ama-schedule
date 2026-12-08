package it.orari.ama

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.ImageView
import java.time.ZoneId
import java.util.concurrent.Executors
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Tutti gli orari della giornata, su due pagine (andata e ritorno) che si sfogliano col dito
 * o con le schede in alto.
 */
class MainActivity : Activity() {
    private val hm = DateTimeFormatter.ofPattern("H:mm")
    private val italiano = Locale.ITALIAN
    private val direzioni = listOf(Direzione.ANDATA, Direzione.RITORNO)
    private lateinit var pager: ViewPager2
    /** Il contenuto di ciascuna pagina, per ridisegnarlo senza ricreare le pagine. */
    private val pagine = arrayOfNulls<LinearLayout>(2)
    private val handler = Handler(Looper.getMainLooper())
    private val rete = Executors.newSingleThreadExecutor()
    private var sezioneNotizie = false
    private var notizie: List<Notizia> = emptyList()
    private lateinit var pagerNotizie: ViewPager2
    private val pagineNotizie = arrayOfNulls<LinearLayout>(2)
    private var inScaricamento = false
    private var errore: String? = null

    /** Ridisegna ogni 30 secondi mentre la schermata è aperta ("tra X min", corse passate). */
    private val tick = object : Runnable {
        override fun run() {
            aggiorna()
            handler.postDelayed(this, 30_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        pager = findViewById(R.id.pager)
        pager.adapter = AdattatorePagine(direzioni.size) { pos, elenco ->
            pagine[pos] = elenco
            riempi(elenco, direzioni[pos])
        }
        pager.offscreenPageLimit = 1
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) = aggiornaSchede(position)
        })
        findViewById<TextView>(R.id.tab_andata).setOnClickListener { pager.currentItem = 0 }
        findViewById<TextView>(R.id.tab_ritorno).setOnClickListener { pager.currentItem = 1 }

        val iniziale = direzioni.indexOf(Stato.direzione(this, LocalDateTime.now()))
        pager.setCurrentItem(iniziale, false)
        aggiornaSchede(iniziale)

        findViewById<View>(R.id.nav_orari).setOnClickListener { mostraSezione(notizie = false) }
        findViewById<View>(R.id.nav_notizie).setOnClickListener { mostraSezione(notizie = true) }
        // Notizie: due pagine (scioperi e servizio / tutte) che si sfogliano come quelle degli orari.
        pagerNotizie = findViewById(R.id.pager_notizie)
        pagerNotizie.adapter = AdattatorePagine(2) { pos, elenco ->
            pagineNotizie[pos] = elenco
            riempiNotizie(elenco, soloImportanti = pos == 0)
        }
        pagerNotizie.offscreenPageLimit = 1
        pagerNotizie.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) = aggiornaFiltri(position)
        })
        findViewById<TextView>(R.id.filtro_importanti).setOnClickListener { pagerNotizie.currentItem = 0 }
        findViewById<TextView>(R.id.filtro_tutte).setOnClickListener { pagerNotizie.currentItem = 1 }
        aggiornaFiltri(0)
        findViewById<ImageView>(R.id.aggiorna_notizie).setOnClickListener { scaricaNotizie() }
        mostraSezione(notizie = savedInstanceState?.getBoolean("notizie") == true)

        notizie = NotizieRepo.locali(this) ?: emptyList()
        disegnaNotizie()
        if (NotizieRepo.vecchie(this)) scaricaNotizie()
        NotizieRepo.pianifica(this)
        OrariWidget.aggiornaTutti(this)

        disegnaAvvisiOrari()
        if (AggiornamentiRepo.vecchio(this)) rete.execute {
            runCatching { AggiornamentiRepo.controlla(applicationContext) }
            runOnUiThread { if (!isFinishing && !isDestroyed) disegnaAvvisiOrari() }
        }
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

    private fun aggiorna() {
        val oggi = LocalDateTime.now().toLocalDate()
        val festivo = Festivi.isFestivo(oggi)
        val giorno = oggi.dayOfWeek.getDisplayName(TextStyle.FULL, italiano).replaceFirstChar { c -> c.uppercase() }
        val mese = oggi.month.getDisplayName(TextStyle.FULL, italiano)
        if (!sezioneNotizie) findViewById<TextView>(R.id.oggi).text =
            "$giorno ${oggi.dayOfMonth} $mese · " + if (festivo) "festivo" else "orario feriale"
        else disegnaStato()
        pagine.forEachIndexed { i, elenco -> elenco?.let { riempi(it, direzioni[i]) } }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("notizie", sezioneNotizie)
    }

    override fun onDestroy() {
        rete.shutdownNow()
        super.onDestroy()
    }

    private fun mostraSezione(notizie: Boolean) {
        sezioneNotizie = notizie
        val entra = findViewById<View>(if (notizie) R.id.sezione_notizie else R.id.sezione_orari)
        val esce = findViewById<View>(if (notizie) R.id.sezione_orari else R.id.sezione_notizie)
        esce.visibility = View.GONE
        if (entra.visibility != View.VISIBLE) {
            entra.alpha = 0f
            entra.visibility = View.VISIBLE
            entra.animate().alpha(1f).setDuration(150).start()
        }
        findViewById<TextView>(R.id.titolo_sezione).text = if (notizie) "Notizie AMA" else "Orari"
        findViewById<View>(R.id.aggiorna_notizie).visibility = if (notizie) View.VISIBLE else View.GONE
        listOf(Triple(R.id.nav_orari_pill, R.id.nav_orari_icona, R.id.nav_orari_testo) to !notizie,
            Triple(R.id.nav_notizie_pill, R.id.nav_notizie_icona, R.id.nav_notizie_testo) to notizie,
        ).forEach { (ids, sel) ->
            findViewById<View>(ids.first).visibility = if (sel) View.VISIBLE else View.INVISIBLE
            findViewById<ImageView>(ids.second).setColorFilter(getColor(if (sel) R.color.tasto_icona else R.color.testo_secondario))
            findViewById<TextView>(ids.third).setTextColor(getColor(if (sel) R.color.testo else R.color.testo_secondario))
        }
        if (notizie) NotizieRepo.segnaViste(this, this.notizie)
        aggiornaPallino()
        aggiorna()
    }

    /** Pallino rosso su "Notizie" se ci sono notizie importanti più recenti dell'ultima vista. */
    private fun aggiornaPallino() {
        val vista = NotizieRepo.ultimaVista(this)
        val nuove = !sezioneNotizie && notizie.any { it.importante && it.data.toInstant().toEpochMilli() > vista }
        findViewById<View>(R.id.nav_notizie_pallino).visibility = if (nuove) View.VISIBLE else View.GONE
    }

    private fun scaricaNotizie() {
        if (inScaricamento) return
        inScaricamento = true
        errore = null
        val icona = findViewById<ImageView>(R.id.aggiorna_notizie)
        icona.animate().rotationBy(360f).setDuration(700).start()
        disegnaStato()
        rete.execute {
            val esito = runCatching { NotizieRepo.scarica(applicationContext) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                inScaricamento = false
                esito.onSuccess { notizie = it }
                    .onFailure { errore = "Non riesco a scaricare le notizie. Controlla la connessione." }
                if (sezioneNotizie) NotizieRepo.segnaViste(this, notizie)
                disegnaNotizie()
                aggiornaPallino()
            }
        }
    }

    /** Nella sezione Notizie il sottotitolo dice quando sono state aggiornate (o l'errore). */
    private fun disegnaStato() {
        if (!sezioneNotizie) return
        val u = NotizieRepo.ultimoAggiornamento(this)?.atZone(ZoneId.systemDefault())
        findViewById<TextView>(R.id.oggi).text = when {
            inScaricamento -> "Aggiornamento in corso…"
            errore != null -> errore
            u == null -> "Dal sito AMA, una volta al giorno"
            u.toLocalDate() == java.time.LocalDate.now() -> "Aggiornate oggi alle ${u.format(hm)}"
            else -> "Aggiornate il ${u.dayOfMonth} ${u.month.getDisplayName(TextStyle.SHORT, italiano)} alle ${u.format(hm)}"
        }
    }

    private fun aggiornaFiltri(selezionata: Int) {
        listOf(R.id.filtro_importanti, R.id.filtro_tutte).forEachIndexed { i, id ->
            findViewById<TextView>(id).apply {
                // Stesso stile delle schede Andata / Ritorno.
                val sel = i == selezionata
                setBackgroundResource(if (sel) R.drawable.segmento_attivo else 0)
                setTextColor(getColor(if (sel) R.color.testo_su_accento else R.color.testo_secondario))
            }
        }
    }

    private fun disegnaNotizie() {
        disegnaStato()
        pagineNotizie.forEachIndexed { i, elenco -> elenco?.let { riempiNotizie(it, soloImportanti = i == 0) } }
    }

    private fun riempiNotizie(lista: LinearLayout, soloImportanti: Boolean) {
        lista.removeAllViews()
        val mostrate = if (soloImportanti) notizie.filter { it.importante } else notizie
        if (mostrate.isEmpty()) {
            lista.addView(card().apply {
                addView(testo(
                    when {
                        notizie.isEmpty() -> "Ancora nessuna notizia scaricata."
                        else -> "Nessuno sciopero o modifica al servizio tra le ultime notizie."
                    }, 15f, R.color.testo_secondario,
                ))
            })
            return
        }
        mostrate.forEach { lista.addView(cardNotizia(it)) }
    }

    private fun cardNotizia(n: Notizia) = card().apply {
        isClickable = true
        isFocusable = true
        foreground = TypedValue().let { tv ->
            theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
            getDrawable(tv.resourceId)
        }
        setOnClickListener { apri(n.link) }
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = when (n.tipo) {
                    TipoNotizia.SCIOPERO -> "Sciopero"
                    TipoNotizia.SERVIZIO -> "Servizio"
                    TipoNotizia.AVVISO -> "Avviso"
                }
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(getColor(if (n.tipo == TipoNotizia.AVVISO) R.color.testo else
                    if (n.tipo == TipoNotizia.SERVIZIO) R.color.testo_su_accento else android.R.color.white))
                setBackgroundResource(when (n.tipo) {
                    TipoNotizia.SCIOPERO -> R.drawable.badge_sciopero
                    TipoNotizia.SERVIZIO -> R.drawable.badge_servizio
                    TipoNotizia.AVVISO -> R.drawable.badge_avviso
                })
                setPadding(dp(10), dp(2), dp(10), dp(2))
            })
            val d = n.data.withZoneSameInstant(ZoneId.systemDefault())
            addView(testo("${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.FULL, italiano)} ${d.year}", 12f, R.color.testo_secondario).apply {
                setPadding(dp(10), 0, 0, 0)
            })
        })
        addView(testo(n.titolo, 16f, R.color.testo).apply {
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 4
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(10), 0, 0)
        })
        if (n.estratto.isNotEmpty()) addView(testo(n.estratto, 14f, R.color.testo_secondario).apply {
            maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, 0)
        })
    }

    /** Apre l'articolo nel browser; solo link web. */
    private fun apri(link: String) {
        val uri = Uri.parse(link)
        if (uri.scheme != "https" && uri.scheme != "http") return
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
    }

    /** Un riquadro per ogni linea di cui AMA ha pubblicato un orario più recente di quello nell'app. */
    private fun disegnaAvvisiOrari() {
        val box = findViewById<LinearLayout>(R.id.avvisi_orari)
        box.removeAllViews()
        val nuovi = AggiornamentiRepo.salvati(this)
        box.visibility = if (nuovi.isEmpty()) View.GONE else View.VISIBLE
        for (n in nuovi) {
            box.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.avviso_bg)
                setPadding(dp(14), dp(10), dp(6), dp(10))
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) }
                isClickable = true
                setOnClickListener { apri(n.url) }
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
                    addView(testo("Nuovo orario AMA · linea ${n.linee}", 14f, R.color.tasto_icona).apply {
                        setTypeface(typeface, Typeface.BOLD)
                    })
                    val d = n.caricato
                    addView(testo(
                        "Pubblicato il ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.FULL, italiano)}: " +
                            "gli orari dell'app potrebbero non essere aggiornati. Tocca per aprire il PDF.",
                        12f, R.color.tasto_icona,
                    ).apply { setPadding(0, dp(2), 0, 0) })
                })
                addView(TextView(this@MainActivity).apply {
                    text = "✕"
                    textSize = 16f
                    gravity = Gravity.CENTER
                    setTextColor(getColor(R.color.tasto_icona))
                    contentDescription = "Nascondi avviso"
                    layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
                    setOnClickListener {
                        AggiornamentiRepo.nascondi(this@MainActivity, n)
                        disegnaAvvisiOrari()
                    }
                })
            })
        }
    }

    private fun aggiornaSchede(selezionata: Int) {
        listOf(R.id.tab_andata, R.id.tab_ritorno).forEachIndexed { i, id ->
            findViewById<TextView>(id).apply {
                val sel = i == selezionata
                setBackgroundResource(if (sel) R.drawable.segmento_attivo else 0)
                setTextColor(getColor(if (sel) R.color.testo_su_accento else R.color.testo_secondario))
                text = if (i == 0) "Andata · Università" else "Ritorno · Corrado IV"
            }
        }
    }

    private fun riempi(elenco: LinearLayout, d: Direzione) {
        val now = LocalDateTime.now()
        val oggi = now.toLocalDate()
        val festivo = Festivi.isFestivo(oggi)
        elenco.removeAllViews()
        val gruppi = OrariWidget.orari(this).per(d, oggi)
        val ora = now.toLocalTime()

        // Prossime partenze: la prima corsa di ogni linea, in ordine di orario.
        elenco.addView(sezione("Prossime partenze").apply { setPadding(dp(4), dp(12), 0, dp(10)) })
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
        // Larghezza minima comune: "Linea A" e "Linea 2UT" occupano lo stesso spazio,
        // così le fermate partono tutte dallo stesso punto.
        minWidth = dp(92)
        gravity = Gravity.CENTER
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
        // Colonna a larghezza fissa e testo allineato a destra: gli orari restano in colonna
        // anche quando "tra X min" cambia lunghezza.
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(dp(104), WRAP_CONTENT)
            addView(testo(t.format(hm), 22f, R.color.testo).apply {
                setTypeface(typeface, Typeface.BOLD)
                fontFeatureSettings = "tnum"
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            })
            addView(testo(traQuanto(t, ora), 12f, R.color.accento).apply {
                gravity = Gravity.END
                maxLines = 1
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            })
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

/**
 * Pagine scorrevoli in verticale per un ViewPager2. Lo spazio in fondo sta dentro il contenuto:
 * così la sfumatura cade sul bordo della pagina e l'ultima card non viene tagliata di netto.
 */
private class AdattatorePagine(
    private val quante: Int,
    private val riempi: (posizione: Int, elenco: LinearLayout) -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    override fun getItemCount() = quante

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val c = parent.context
        val dp = c.resources.displayMetrics.density
        val elenco = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, (28 * dp).toInt())
        }
        val scroll = ScrollView(c).apply {
            layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, MATCH_PARENT)
            isVerticalScrollBarEnabled = false
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength((24 * dp).toInt())
            addView(elenco, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        return object : RecyclerView.ViewHolder(scroll) {}
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        riempi(position, (holder.itemView as ScrollView).getChildAt(0) as LinearLayout)
    }
}
