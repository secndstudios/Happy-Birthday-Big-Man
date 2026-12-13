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
        val g = com.imanol.studio.ui.FitText(context, 16f).apply {
            text = Fmt.greeting()
            typeface = Look.mono
            letterSpacing = -0.05f
            includeFontPadding = false
            setTextColor(Look.ink)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, minOf(Look.base * 1.8f, 37f))
            accessibilityHeading()
        }
        add(g)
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
        add(scoreLine(g.home.name, g.home.score, g.home.name.contains("Baskonia")))
        add(scoreLine(g.away.name, g.away.score, g.away.name.contains("Baskonia")))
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
                add(title(f.home + " – " + f.away, 1.3f))
                add(text(Fmt.matchTime(f.time), 0.85f))
                onTap("$label: ${f.home} contra ${f.away}, ${f.comp}, ${Fmt.matchTime(f.time)}. Ver partidos") { host.go(Route(Route.PARTIDOS)) }
            }
        }
    }

    private fun Context.tiles(): View {
        val items = listOf(
            "Baskonia" to { host.go(Route(Route.DEPORTES, "baskonia")) },
            "Alavés" to { host.go(Route(Route.DEPORTES, "alaves")) },
            "Baloncesto" to { host.tab(1) },
            "Vídeos" to { host.tab(2) },
            "Economía" to { host.tab(3) },
            "Partidos" to { host.go(Route(Route.PARTIDOS)) },
        )
        val grid = vbox(10)
        items.chunked(3).forEach { rowItems ->
            val r = hbox(10)
            rowItems.forEach { (label, go) ->
                // Una sola línea: si no cabe (Baloncesto con letra grande), la letra se reduce un poco.
                val t = text(label, 0.85f, Weight.BOLD, fit = true).apply {
                    gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
                    minHeight = dp(88)
                    pad(8, 10)
                    background = GlassDrawable(dpf(14f))
                    onTap(label, go)
                }
                r.add(t, 0, WRAP, 1f)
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
                onTap("${n.tag}. ${n.title}. ${n.source}") { host.go(Route(Route.LECTOR, n.id)) }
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
        videos.forEach { out += videoRow(host, it) }
        if (chans.isEmpty()) out += block("empty") { ctx -> ctx.emptyNote("No tienes canales. Toca «Añadir o quitar canales» para elegir los que quieras.") }
        else if (videos.isEmpty()) out += block("wait") { ctx -> ctx.emptyNote(if (repo.offline) "Sin conexión. Los vídeos saldrán en cuanto haya internet." else "Cargando los vídeos…") }
        return out
    }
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
        out += block("markets") { ctx -> ctx.marketsCard(host, Int.MAX_VALUE) }
        out += block("course") { ctx ->
            ctx.card().apply {
                pad(16, 14)
                add(ctx.title("Mi curso: Inversión Racional"))
                add(ctx.text("Abrir el curso", 0.8f).pad(0, 4, 0, 0))
                onTap("Mi curso: Inversión Racional. Abrir el curso") { openCourse(host) }
            }
        }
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
        val items = listOf(
            Triple("Feliz cumpleaños", "Un mensaje para ti", { host.go(Route(Route.CUMPLE)) }),
            Triple("Marcador en directo", "El partido del Baskonia o del Alavés", { host.go(Route(Route.MARCADOR)) }),
            Triple("Partidos", "Calendario y cómo verlos gratis", { host.go(Route(Route.PARTIDOS)) }),
            Triple("Jugadores", "Plantillas y estadísticas", { host.go(Route(Route.JUGADORES)) }),
            Triple("Canales de YouTube", "Elige qué canales ver", { host.go(Route(Route.CANALES)) }),
            Triple("Mi bolsa", "Busca y fija tus valores", { host.go(Route(Route.MI_BOLSA)) }),
            Triple("Guardados", "Noticias y vídeos que has guardado", { host.go(Route(Route.GUARDADOS)) }),
            Triple("Mi curso", "Inversión Racional", { openCourse(host) }),
            Triple("Buscar", "En todas las noticias", { host.go(Route(Route.BUSCAR)) }),
            Triple("Ajustes", "Letra, tema, avisos y más", { host.go(Route(Route.AJUSTES)) }),
        )
        return items.mapIndexed { i, (label, sub, go) ->
            Row(key = "more:$label", kind = "more", gapDp = 10, enter = true, make = { ctx ->
                ctx.hbox(14).apply {
                    background = GlassDrawable(dpf(14f))
                    minimumHeight = dp(72)
                    pad(16, 14)
                    val t = ctx.vbox(2)
                    t.add(ctx.text("", 1.05f, Weight.BOLD))
                    t.add(ctx.text("", 0.75f, color = Look.muted))
                    add(t, 0, WRAP, 1f)
                    add(ctx.text("›", 1.4f, Weight.BOLD, Look.muted), WRAP, WRAP)
                }
            }, bind = { v ->
                val t = (v as LinearLayout).getChildAt(0) as LinearLayout
                (t.getChildAt(0) as TextView).text = label
                (t.getChildAt(1) as TextView).text = sub
                v.onTap("$label. $sub", go)
            })
        }
    }
}

