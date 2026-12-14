package com.imanol.studio.screens

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.imanol.studio.R
import com.imanol.studio.core.Fmt
import com.imanol.studio.data.LiveGame
import com.imanol.studio.data.NewsFilter
import com.imanol.studio.data.NewsItem
import com.imanol.studio.ui.Countdown
import com.imanol.studio.ui.GlassDrawable
import com.imanol.studio.ui.LiveDot
import com.imanol.studio.ui.Look
import com.imanol.studio.ui.MATCH
import com.imanol.studio.ui.Row
import com.imanol.studio.ui.WRAP
import com.imanol.studio.ui.Weight
import com.imanol.studio.ui.accessibilityHeading
import com.imanol.studio.ui.add
import com.imanol.studio.ui.block
import com.imanol.studio.ui.card
import com.imanol.studio.ui.chipRow
import com.imanol.studio.ui.dp
import com.imanol.studio.ui.dpf
import com.imanol.studio.ui.gap
import com.imanol.studio.ui.hbox
import com.imanol.studio.ui.icon
import com.imanol.studio.ui.line
import com.imanol.studio.ui.onTap
import com.imanol.studio.ui.pad
import com.imanol.studio.ui.rounded
import com.imanol.studio.ui.text
import com.imanol.studio.ui.title
import com.imanol.studio.ui.vbox

/** Curso «Inversión Racional» (dirección confirmada por Imanol). */
const val COURSE_URL: String = "https://inversionracional.mykajabi.com/login"

fun openCourse(host: Host) {
    if (COURSE_URL.isEmpty()) host.say("El enlace al curso llegará muy pronto.") else host.openUrl(COURSE_URL)
}

fun filteredNews(host: Host): List<NewsItem> = NewsFilter.apply(host.repo.news().data, host.prefs)

/** Cinta que se mueve sola (como la de bolsa), dentro de una tarjeta de cristal. */
fun marqueeRow(key: String, label: String, items: List<com.imanol.studio.ui.TickerView.Item>, em: Float = 0.85f, onPick: (String) -> Unit): Row =
    block(key) { ctx ->
        android.widget.FrameLayout(ctx).apply {
            background = GlassDrawable(dpf(16f))
            clipToOutline = true
            addView(com.imanol.studio.ui.TickerView(ctx).apply {
                this.em = em
                secondsPerItem = 7f
                this.label = label
                setItems(items)
                this.onPick = { id -> onPick(id) }
            }, android.widget.FrameLayout.LayoutParams(MATCH, dp(52)))
        }
    }

/** Fila horizontal de filtros, de borde a borde. */
fun filterRow(key: String, items: List<Triple<String, Boolean, () -> Unit>>): Row =
    block(key, bleed = true) { ctx -> ctx.chipRow(items).apply { setPadding(dp(16), 0, dp(16), dp(4)) } }

// =====================================================================
// Inicio
// =====================================================================

class HomeScreen(host: Host) : Screen(host) {
    override val title = "Studio"
    override val tab = 0
    override val topGapDp = 18

    override fun rows(): List<Row> {
        val out = ArrayList<Row>()
        out += block("greet") { ctx -> ctx.greeting() }
        val heads = filteredNews(host).take(8)
        if (prefs.on("hLatest") && heads.isNotEmpty()) out += marqueeRow("heads", "Titulares", heads.map {
            com.imanol.studio.ui.TickerView.Item(it.id, it.tag, it.title, "", Look.muted, it.tag + ": " + it.title)
        }) { id -> host.showNews(id) }
        if (prefs.on("hLive") && prefs.on("favB")) out += block("baskonia") { ctx -> ctx.baskoniaCard() }
        if (prefs.on("hLive") && prefs.on("favA")) out += block("alaves") { ctx -> ctx.nextMatchCard("alaves", "Próximo partido del Alavés") }
        if (prefs.on("hPlayers")) out += block("players") { ctx -> ctx.myPlayersCard(host) }
        if (prefs.on("hMarkets")) out += block("markets") { ctx -> ctx.marketsCard(host, 4) }
        if (prefs.on("hTiles")) out += block("tiles") { ctx -> ctx.tiles() }
        if (prefs.on("hLatest")) out += block("latest") { ctx -> ctx.latest() }
        if (prefs.on("hQuote")) out += block("quote") { ctx -> ctx.quoteOfDay() }
        return out
    }

    private fun Context.greeting(): View = vbox(2).apply {
        add(text(Fmt.today(), 0.85f, color = Look.muted))
        // Tiene que caber en una línea: min(base × 1,8; 37 sp) y, si aun así no cabe, se reduce.
        val row = hbox(10)
        val g = com.imanol.studio.ui.FitText(context, 16f).apply {
            text = Fmt.greeting()
            typeface = Look.mono
            letterSpacing = -0.05f
            includeFontPadding = false
            setTextColor(Look.ink)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, minOf(Look.base * 1.8f, 37f))
            accessibilityHeading()
        }
        row.add(g, 0, WRAP, 1f)
        // Amanecer por la mañana, atardecer por la tarde y luna por la noche (en color).
        val h = java.time.LocalTime.now(Fmt.zone).hour
        val sky = when (h) { in 6..13 -> R.drawable.ic_sunrise; in 14..20 -> R.drawable.ic_sunset; else -> R.drawable.ic_moon }
        val size = (minOf(Look.base * 1.8f, 37f) * 1.25f).toInt()
        row.add(android.widget.ImageView(context).apply {
            setImageResource(sky)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            if (Look.anim) { alpha = 0f; translationY = dpf(6f); animate().alpha(1f).translationY(0f).setStartDelay(200).setDuration(600).start() }
        }, dp(size), dp(size))
        add(row)
        if (repo.offline) add(text("Sin conexión: te enseño lo último que tengo guardado.", 0.8f, color = Look.muted).pad(0, 6, 0, 0))
    }

    private fun Context.baskoniaCard(): View {
        val live = repo.live().data.firstOrNull { it.team == "baskonia" && it.status == "live" }
        return if (live != null) liveCard(live) else nextMatchCard("baskonia", "Próximo partido del Baskonia")
    }

    private fun Context.liveCard(g: LiveGame): View = card().apply {
        pad(16, 14, 16, 16)
        val top = hbox(8)
        top.add(LiveDot(context), dp(10), dp(10))
        top.add(text("Baskonia en directo · ${g.periodLabel}, ${g.clock}", 0.8f, Weight.MEDIUM), 0, WRAP, 1f)
        add(top)
        add(teamLine(host, g.home.name, g.home.crest, g.home.score ?: 0, 1.3f, mono = true, crestDp = 34).pad(0, 6, 0, 0))
        add(teamLine(host, g.away.name, g.away.crest, g.away.score ?: 0, 1.3f, mono = true, crestDp = 34).pad(0, 6, 0, 0))
        add(text("Toca para ver el marcador completo", 0.8f).pad(0, 4, 0, 0))
        val desc = "Baskonia en directo, ${g.periodLabel}, ${g.clock}. ${g.home.name} ${g.home.score}, ${g.away.name} ${g.away.score}. Ver el marcador completo"
        onTap(desc) { host.go(Route(Route.MARCADOR, g.id)) }
    }

    private fun Context.scoreLine(name: String, score: Int?, ours: Boolean): View = hbox(8).apply {
        pad(0, 4, 0, 0)
        add(title(name, 1.3f).apply { maxLines = 2 }, 0, WRAP, 1f)
        add(title(score?.toString() ?: "–", 1.8f), WRAP, WRAP)
    }

    private fun Context.nextMatchCard(team: String, label: String): View {
        val f = repo.fixtures().data.firstOrNull { it.team == team && it.time > System.currentTimeMillis() }
        return card().apply {
            pad(16, 14)
            gap4()
            if (f == null) {
                add(text(label, 0.8f, Weight.MEDIUM))
                add(text("Sin partidos en el calendario.", 0.9f, color = Look.muted))
            } else {
                add(text("$label · ${f.comp}", 0.8f, Weight.MEDIUM))
                add(teamLine(host, f.home, f.homeCrest, null, 1.2f, mono = true, crestDp = 32).pad(0, 4, 0, 0))
                add(teamLine(host, f.away, f.awayCrest, null, 1.2f, mono = true, crestDp = 32))
                add(text(Fmt.matchTime(f.time), 0.85f))
                add(Countdown(context, f.time))
                onTap("$label: ${f.home} contra ${f.away}, ${f.comp}, ${Fmt.matchTime(f.time)}. Ver partidos") { host.go(Route(Route.PARTIDOS)) }
            }
        }
    }

    /** Escudo de un equipo, sacado de su calendario. */
    private fun crestOf(team: String, name: String): String? = repo.fixtures().data.firstOrNull { it.team == team }?.let { f ->
        if (f.home.contains(name)) f.homeCrest else if (f.away.contains(name)) f.awayCrest else null
    }

    private fun Context.tiles(): View {
        class Tile(val label: String, val icon: Int, val crest: String?, val go: () -> Unit)
        val items = listOf(
            Tile("Baskonia", R.drawable.ic_tab_deportes, crestOf("baskonia", "Baskonia")) { host.go(Route(Route.DEPORTES, "baskonia")) },
            Tile("Alavés", R.drawable.ic_tab_deportes, crestOf("alaves", "Alavés")) { host.go(Route(Route.DEPORTES, "alaves")) },
            Tile("Baloncesto", R.drawable.ic_tab_deportes, null) { host.tab(1) },
            Tile("Vídeos", R.drawable.ic_tab_videos, null) { host.tab(2) },
            Tile("Economía", R.drawable.ic_tab_economia, null) { host.tab(3) },
            Tile("Partidos", R.drawable.ic_calendar, null) { host.go(Route(Route.PARTIDOS)) },
        )
        val grid = vbox(10)
        items.chunked(3).forEach { rowItems ->
            val r = hbox(10)
            rowItems.forEach { t ->
                val cell = vbox(8).apply {
                    gravity = Gravity.CENTER
                    minimumHeight = dp(96)
                    pad(6, 12)
                    background = GlassDrawable(dpf(14f))
                    // Escudo si es un equipo; si no (o con «Modo ahorro»), un icono de línea.
                    val logo = crest(host, t.crest, 36) ?: icon(t.icon, 32)
                    add(logo, dp(36), dp(36))
                    (logo.layoutParams as LinearLayout.LayoutParams).gravity = Gravity.CENTER_HORIZONTAL
                    // Una sola línea: si no cabe (Baloncesto con letra grande), la letra se reduce un poco.
                    add(text(t.label, 0.85f, Weight.BOLD, fit = true).apply { gravity = Gravity.CENTER })
                    onTap(t.label, t.go)
                }
                r.add(cell, 0, WRAP, 1f)
            }
            grid.add(r)
        }
        return grid
    }

    private fun Context.latest(): View = card().apply {
        add(title("Lo último").pad(16, 14, 16, 6))
        val news = filteredNews(host).take(4)
        news.forEachIndexed { i, n ->
            add(line())
            add(vbox(4).pad(16, 12).apply {
                add(text(n.tag, 0.75f, Weight.BOLD, Look.muted))
                add(text(n.title, 1f, Weight.MEDIUM))
                add(text(n.source + ", " + Fmt.ago(n.time), 0.75f, color = Look.muted))
                onTap("${n.tag}. ${n.title}. ${n.source}") { host.showNews(n.id) }
                com.imanol.studio.ui.Enter.row(this, i)
            })
        }
        if (news.isEmpty()) add(text(when {
            repo.news().updated <= 0 && repo.offline -> "Sin conexión. Las noticias llegarán en cuanto haya internet."
            repo.news().updated <= 0 -> "Cargando las noticias…"
            else -> "No hay noticias de las fuentes elegidas."
        }, 0.85f, color = Look.muted).pad(16, 12))
    }

    private fun Context.quoteOfDay(): View = card().apply {
        pad(16)
        gap4(8)
        val (q, who) = QUOTES[(java.time.LocalDate.now().dayOfYear) % QUOTES.size]
        add(text("Frase del día · Inversión Racional", 0.8f, Weight.MEDIUM))
        add(text("«$q»", 1.05f))
        add(text(who, 0.8f))
        onTap("Frase del día: $q. $who. Abrir mi curso") { openCourse(host) }
    }

    companion object {
        /** Frases conocidas de inversión, con su autor. Una por día. */
        val QUOTES = listOf(
            "El mayor problema del inversor, e incluso su peor enemigo, probablemente sea él mismo." to "Benjamin Graham",
            "El precio es lo que pagas; el valor es lo que obtienes." to "Warren Buffett",
            "Sé temeroso cuando otros son codiciosos, y codicioso cuando otros son temerosos." to "Warren Buffett",
            "A corto plazo, el mercado es una máquina de votar; a largo plazo, es una máquina de pesar." to "Benjamin Graham",
            "El riesgo viene de no saber lo que estás haciendo." to "Warren Buffett",
            "Conoce lo que tienes y por qué lo tienes." to "Peter Lynch",
            "No busques la aguja en el pajar: compra el pajar entero." to "John C. Bogle",
            "Las cuatro palabras más peligrosas al invertir son: «esta vez es diferente»." to "John Templeton",
            "El mercado es un mecanismo para pasar dinero del impaciente al paciente." to "Warren Buffett",
            "Regla número uno: no pierdas dinero. Regla número dos: no olvides la regla número uno." to "Warren Buffett",
        )
    }
}

private fun LinearLayout.gap4(px: Int = 4) = gap(px)

// =====================================================================
// Deportes
// =====================================================================

class SportsScreen(host: Host, initial: String) : Screen(host) {
    override val title = "Deportes"
    override val tab = 1
    private var filter = initial.ifEmpty { "todo" }

    override fun rows(): List<Row> {
        val opts = listOf("todo" to "Todo", "baskonia" to "Baskonia", "alaves" to "Alavés", "Liga Endesa" to "Liga Endesa", "Euroliga" to "Euroliga", "NBA" to "NBA")
        val out = ArrayList<Row>()
        out += filterRow("chips", opts.map { (v, l) -> Triple(l, v == filter, { filter = v; host.refresh() }) })
        val now = System.currentTimeMillis()
        val fx = repo.fixtures().data.filter { (it.team == "baskonia" && prefs.on("favB")) || (it.team == "alaves" && prefs.on("favA")) }
        val strip = (fx.filter { it.homeScore != null }.takeLast(4) + fx.filter { it.homeScore == null && it.time > now }.take(4))
        if (strip.isNotEmpty()) out += marqueeRow("results", "Resultados y próximos partidos", strip.map { f ->
            val played = f.homeScore != null
            val score = if (played) "${f.home} ${f.homeScore}-${f.awayScore} ${f.away}" else "${f.home} – ${f.away}"
            val whenText = if (played) "Final" else Fmt.matchTime(f.time)
            com.imanol.studio.ui.TickerView.Item("p", f.comp, score, whenText, if (played) Look.muted else Look.down, "${f.comp}: $score, $whenText")
        }) { host.go(Route(Route.PARTIDOS)) }
        // Radio Vitoria, para escuchar los partidos en directo y gratis.
        out += block("radio") { ctx ->
            ctx.hbox(14).apply {
                background = GlassDrawable(dpf(16f))
                minimumHeight = dp(72)
                pad(16, 12)
                add(ctx.icon(R.drawable.ic_radio, 40, Look.bg).apply {
                    background = rounded(Look.ink, 22); setPadding(dp(8), dp(8), dp(8), dp(8))
                }, dp(44), dp(44))
                val t = ctx.vbox(2)
                t.add(ctx.text("Radio Vitoria", 1f, Weight.BOLD))
                t.add(ctx.text("Escucha los partidos en directo, gratis", 0.75f, color = Look.muted))
                add(t, 0, WRAP, 1f)
                add(LiveDot(ctx), dp(10), dp(10))
                onTap("Radio Vitoria. Escuchar los partidos en directo") { openRadio(host) }
            }
        }
        out += block("players") { ctx -> ctx.myPlayersCard(host) }
        if (filter == "alaves") out += block("ala-fixtures") { ctx -> ctx.fixturesCard(host, "alaves", "Próximos partidos del Alavés", 4) }
        val news = filteredNews(host).filter { n ->
            n.section == "basket" && when (filter) {
                "todo" -> true
                "baskonia", "alaves" -> n.team == filter
                else -> n.tag == filter
            }
        }
        news.forEach { out += newsRow(host, it) }
        if (news.isEmpty()) out += block("empty") { ctx -> ctx.emptyNote(if (repo.news().updated <= 0) (if (repo.offline) "Sin conexión." else "Cargando las noticias…") else "No hay noticias con este filtro.") }
        return out
    }
}

// =====================================================================
// Vídeos
// =====================================================================

class VideosScreen(host: Host) : Screen(host) {
    fun Context.featured(list: List<com.imanol.studio.data.Video>): View = com.imanol.studio.ui.AutoCarousel(this).apply {
        setPadding(dp(16), 0, dp(16), 0)
        row.gap(12)
        list.forEach { v -> row.add(featuredCard(host, v), dp(260), WRAP) }
    }

    override val title = "Vídeos"
    override val tab = 2
    private var channel = "todo"

    override fun rows(): List<Row> {
        val chans = prefs.channels
        if (chans.none { it.id == channel }) channel = "todo"
        val out = ArrayList<Row>()
        out += filterRow("chips", listOf(Triple("Todos", channel == "todo", { channel = "todo"; host.refresh() })) +
            chans.map { c -> Triple(c.name, c.id == channel, { channel = c.id; host.refresh() }) })
        out += block("manage") { ctx ->
            ctx.hbox(12).apply {
                background = GlassDrawable(dpf(16f))
                minimumHeight = dp(64)
                pad(14, 12)
                add(ctx.icon(R.drawable.ic_plus, 40, Look.bg).apply {
                    background = rounded(Look.ink, 20); setPadding(dp(9), dp(9), dp(9), dp(9))
                }, dp(40), dp(40))
                val t = ctx.vbox(2)
                t.add(ctx.text("Añadir o quitar canales", 1f, Weight.BOLD))
                t.add(ctx.text(if (chans.size == 1) "1 canal" else "${chans.size} canales", 0.7f, color = Look.muted))
                add(t, 0, WRAP, 1f)
                onTap("Añadir o quitar canales. Tienes ${chans.size}") { host.go(Route(Route.CANALES)) }
            }
        }
        val videos = repo.videos(chans).data.filter { channel == "todo" || it.channelId == channel }
        if (videos.size > 2 && !prefs.on("saver")) out += block("featured", bleed = true) { ctx -> ctx.featured(videos.take(6)) }
        videos.forEach { out += videoRow(host, it) }
        if (chans.isEmpty()) out += block("empty") { ctx -> ctx.emptyNote("No tienes canales. Toca «Añadir o quitar canales» para elegir los que quieras.") }
        else if (videos.isEmpty()) out += block("wait") { ctx -> ctx.emptyNote(if (repo.offline) "Sin conexión. Los vídeos saldrán en cuanto haya internet." else "Cargando los vídeos…") }
        return out
    }
}

/** Carrusel de vídeos destacados que avanza solo. */
private fun Context.featuredCard(host: Host, v: com.imanol.studio.data.Video): View = vbox().apply {
    background = GlassDrawable(dpf(16f))
    clipToOutline = true
    val thumb = android.widget.FrameLayout(context).apply { background = thumbFor(v.channelId) }
    val img = android.widget.ImageView(context).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
    thumb.addView(img, android.widget.FrameLayout.LayoutParams(MATCH, MATCH))
    thumb.addView(android.widget.ImageView(context).apply { setImageResource(R.drawable.ic_play); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO },
        android.widget.FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER))
    v.thumb?.let { com.imanol.studio.ui.Images.load(img, it, dp(300)) }
    add(thumb, MATCH, dp(150))
    add(vbox(2).pad(12, 10).apply {
        add(text(v.channel, 0.7f, Weight.BOLD, Look.muted, lines = 1))
        add(text(v.title, 0.85f, Weight.MEDIUM, lines = 2))
    })
    onTap("Destacado: ${v.channel}. ${v.title}. Ver en YouTube") { host.openVideo(v) }
}

// =====================================================================
// Economía
// =====================================================================

class EconomyScreen(host: Host) : Screen(host) {
    override val title = "Economía"
    override val tab = 3
    private var filter = "todo"

    override fun rows(): List<Row> {
        val out = ArrayList<Row>()
        val opts = listOf("todo" to "Todo", "Mercados" to "Mercados", "Mundo" to "Mundo", "Bancos centrales" to "Bancos centrales")
        out += filterRow("chips", opts.map { (v, l) -> Triple(l, v == filter, { filter = v; host.refresh() }) })
        val movers = pinnedQuotes(host).sortedByDescending { kotlin.math.abs(it.pct) }
        if (movers.size > 1) out += marqueeRow("movers", "Lo que más se mueve hoy", movers.map {
            com.imanol.studio.ui.TickerView.Item(it.id, it.name, Fmt.price(it.price, it.decimals, it.currency), (if (it.pct >= 0) "▲ " else "▼ ") + Fmt.pct(it.pct), Look.changeColor(it.pct), spokenQuote(it))
        }) { id -> host.go(Route(Route.VALOR, id)) }
        out += block("markets") { ctx -> ctx.marketsCard(host, Int.MAX_VALUE) }
        out += block("course") { ctx ->
            ctx.card().apply {
                pad(16, 14)
                add(ctx.title("Mi curso: Inversión Racional"))
                add(ctx.text("Abrir el curso", 0.8f).pad(0, 4, 0, 0))
                onTap("Mi curso: Inversión Racional. Abrir el curso") { openCourse(host) }
            }
        }
        out += block("sources") { ctx -> ctx.sourcesLink(host) }
        val news = filteredNews(host).filter { it.section == "econ" && (filter == "todo" || it.tag == filter) }
        news.forEach { out += newsRow(host, it) }
        if (news.isEmpty()) out += block("empty") { ctx -> ctx.emptyNote(if (repo.news().updated <= 0) (if (repo.offline) "Sin conexión." else "Cargando las noticias…") else "No hay noticias con este filtro.") }
        return out
    }
}

// =====================================================================
// Más
// =====================================================================

class MoreScreen(host: Host) : Screen(host) {
    override val title = "Más"
    override val tab = 4

    override fun rows(): List<Row> {
        class Item(val label: String, val sub: String, val icon: Int, val go: () -> Unit)
        val items = listOf(
            Item("Marcador en directo", "El partido del Baskonia o del Alavés", R.drawable.ic_scoreboard) { host.go(Route(Route.MARCADOR)) },
            Item("Partidos", "Calendario y cómo verlos gratis", R.drawable.ic_calendar) { host.go(Route(Route.PARTIDOS)) },
            Item("Jugadores", "Plantillas y estadísticas", R.drawable.ic_person) { host.go(Route(Route.JUGADORES)) },
            Item("Canales de YouTube", "Elige qué canales ver", R.drawable.ic_tab_videos) { host.go(Route(Route.CANALES)) },
            Item("Mi bolsa", "Busca y fija tus valores", R.drawable.ic_tab_economia) { host.go(Route(Route.MI_BOLSA)) },
            Item("Guardados", "Noticias y vídeos que has guardado", R.drawable.ic_bookmark) { host.go(Route(Route.GUARDADOS)) },
            Item("Mi curso", "Inversión Racional", R.drawable.ic_school) { openCourse(host) },
            Item("Buscar", "En todas las noticias", R.drawable.ic_search) { host.go(Route(Route.BUSCAR)) },
            Item("Ajustes", "Letra, tema, avisos y más", R.drawable.ic_settings) { host.go(Route(Route.AJUSTES)) },
        )
        val cake = block("cake") { ctx ->
            android.widget.FrameLayout(ctx).apply {
                background = GlassDrawable(dpf(14f))
                minimumHeight = dp(96)
                val icon = ctx.icon(R.drawable.ic_cake, 64).apply { scaleType = android.widget.ImageView.ScaleType.FIT_CENTER }
                addView(icon, android.widget.FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER))
                // La tarta «respira» despacio si las animaciones están activadas.
                if (Look.anim) android.animation.ObjectAnimator.ofPropertyValuesHolder(icon,
                    android.animation.PropertyValuesHolder.ofFloat("scaleX", 1f, 1.08f), android.animation.PropertyValuesHolder.ofFloat("scaleY", 1f, 1.08f)).apply {
                    duration = 1400; repeatMode = android.animation.ValueAnimator.REVERSE; repeatCount = android.animation.ValueAnimator.INFINITE; start()
                }
                // Huevo de Pascua: solo la tarta, sin llevar a ningún sitio.
                contentDescription = "Feliz cumpleaños"
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            }
        }
        return listOf(cake) + items.mapIndexed { i, item ->
            val label = item.label; val sub = item.sub; val go = item.go
            Row(key = "more:$label", kind = "more2", gapDp = 10, enter = true, make = { ctx ->
                ctx.hbox(14).apply {
                    background = GlassDrawable(dpf(14f))
                    minimumHeight = dp(72)
                    pad(16, 14)
                    add(ctx.icon(R.drawable.ic_tab_mas, 30), dp(30), dp(30))
                    val t = ctx.vbox(2)
                    t.add(ctx.text("", 1.05f, Weight.BOLD))
                    t.add(ctx.text("", 0.75f, color = Look.muted))
                    add(t, 0, WRAP, 1f)
                    add(ctx.text("›", 1.4f, Weight.BOLD, Look.muted), WRAP, WRAP)
                }
            }, bind = { v ->
                ((v as LinearLayout).getChildAt(0) as android.widget.ImageView).setImageResource(item.icon)
                val t = v.getChildAt(1) as LinearLayout
                (t.getChildAt(0) as TextView).text = label
                (t.getChildAt(1) as TextView).text = sub
                v.onTap("$label. $sub", go)
            })
        }
    }
}

