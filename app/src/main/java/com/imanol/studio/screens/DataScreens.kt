package com.imanol.studio.screens

import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.imanol.studio.R
import com.imanol.studio.core.Fmt
import com.imanol.studio.data.Channel
import com.imanol.studio.data.Season
import com.imanol.studio.ui.Btn
import com.imanol.studio.ui.Enter
import com.imanol.studio.ui.GlassDrawable
import com.imanol.studio.ui.LineChartView
import com.imanol.studio.ui.Look
import com.imanol.studio.ui.Row
import com.imanol.studio.ui.WRAP
import com.imanol.studio.ui.Weight
import com.imanol.studio.ui.accessibilityHeading
import com.imanol.studio.ui.add
import com.imanol.studio.ui.block
import com.imanol.studio.ui.button
import com.imanol.studio.ui.card
import com.imanol.studio.ui.chipRow
import com.imanol.studio.ui.dp
import com.imanol.studio.ui.dpf
import com.imanol.studio.ui.hbox
import com.imanol.studio.ui.line
import com.imanol.studio.ui.note
import com.imanol.studio.ui.onTap
import com.imanol.studio.ui.pad
import com.imanol.studio.ui.rounded
import com.imanol.studio.ui.segmented
import com.imanol.studio.ui.text
import com.imanol.studio.ui.title
import com.imanol.studio.ui.vbox

/** Espera a que se deje de escribir (0,6 s) antes de buscar: así no se gasta cuota con cada letra. */
class Debounce(private val ms: Long = 600) {
    private val h = Handler(Looper.getMainLooper())
    fun run(f: () -> Unit) { h.removeCallbacksAndMessages(null); h.postDelayed(f, ms) }
}

// =====================================================================
// Página de un valor
// =====================================================================

class QuoteScreen(host: Host, private val id: String) : Screen(host) {
    override val title: String get() = repo.quote(id)?.name ?: "Valor"
    override val tab = 3
    private var period = "1D"
    private var comparing = false

    override fun rows(): List<Row> {
        val q = repo.quote(id) ?: return listOf(block("none") { ctx -> ctx.emptyNote(when {
            repo.workerBlocked -> "Ahora mismo no se puede consultar este valor: el servidor está bloqueado (pasa durante los partidos de LaLiga). Los valores fijados sí se ven. Prueba más tarde."
            repo.offline -> "Sin conexión. Este valor saldrá en cuanto haya internet."
            else -> "Cargando el valor…"
        }) })
        val pinned = id in prefs.pins
        val ser = repo.series(id, period)
        val useSeries = period != "1D" && ser != null && ser.size > 1
        val perChange = if (useSeries) (ser!!.last() / ser.first() - 1) * 100 else q.pct
        val perAbs = if (useSeries) ser!!.last() - ser.first() else q.change
        val perWord = mapOf("1D" to "hoy", "1S" to "esta semana", "1M" to "este mes", "1A" to "este año")[period]!!
        val color = Look.changeColor(perChange)
        val out = ArrayList<Row>()

        out += block("main") { ctx ->
            ctx.card().apply {
                pad(14, 16, 14, 10)
                add(ctx.text(q.full, 0.8f, color = Look.muted))
                add(ctx.title(Fmt.price(q.price, q.decimals, q.currency), 2.3f).pad(0, 4))
                val arrow = if (perChange >= 0) "▲" else "▼"
                val main = if (prefs.changeInPoints) Fmt.signed(perAbs, q.decimals) + " (" + Fmt.pct(perChange) + ")" else Fmt.pct(perChange) + " (" + Fmt.signed(perAbs, q.decimals) + ")"
                val chg = ctx.hbox(6)
                chg.add(ctx.text("$arrow $main", 0.95f, Weight.BOLD, color), WRAP, WRAP)
                chg.add(ctx.text(perWord, 0.95f, color = Look.muted), WRAP, WRAP)
                chg.contentDescription = Fmt.pctSpoken(perChange) + " " + perWord
                chg.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                add(chg)
                add(ctx.note(marketNote(host), 0.65f).pad(0, 4, 0, 0))
                val opts = listOf("1D", "1S", "1M", "1A")
                add(ctx.segmented(listOf("Día", "Semana", "Mes", "Año"), opts.indexOf(period), heightDp = 48, radiusDp = 9) {
                    period = opts[it]; host.refresh()
                }.pad(0, 12, 0, 8))
                val sym = this@QuoteScreen.id
                val cd = repo.candles(sym, period)
                if (cd != null && cd.size > 1) {
                    // Comparar con el mercado: el S&P 500 (o, para el propio S&P 500, el Nasdaq 100).
                    val cmpId = if (sym == "SPY") "QQQ" else "SPY"
                    val cmpName = if (sym == "SPY") "Nasdaq 100" else "S&P 500"
                    val cmp = if (comparing) repo.candles(cmpId, period) else null
                    add(com.imanol.studio.ui.ProChart(ctx).apply {
                        data = cd; this.color = color; decimals = q.decimals
                        baseline = if (period == "1D") q.prevClose else null
                        candles = prefs.on("chartCandles"); averages = prefs.on("chartAvg")
                        compare = cmp; compareName = cmpName
                        contentDescription = "Gráfica de ${q.name} $perWord: ${Fmt.pctSpoken(perChange)}. Desliza el dedo para ver cada punto."
                        show(com.imanol.studio.ui.Enter.fresh)
                    }, LinearLayout.LayoutParams.MATCH_PARENT, dp(210))
                    val axis = ctx.hbox().pad(0, 4, 0, 0)
                    val (from, to) = mapOf("1D" to ("Apertura" to "Ahora"), "1S" to ("Hace una semana" to "Hoy"), "1M" to ("Hace un mes" to "Hoy"), "1A" to ("Hace un año" to "Hoy"))[period]!!
                    axis.add(ctx.text(from, 0.7f, color = Look.muted), 0, WRAP, 1f)
                    axis.add(ctx.text(to, 0.7f, color = Look.muted).apply { gravity = Gravity.END }, 0, WRAP, 1f)
                    axis.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    add(axis)
                    // Herramientas: tres interruptores sencillos (se recuerdan, salvo la comparación).
                    val tools = listOf(
                        Triple("Velas", prefs.on("chartCandles"), { prefs.set("chartCandles", !prefs.on("chartCandles")); host.refresh() }),
                        Triple("Medias", prefs.on("chartAvg"), { prefs.set("chartAvg", !prefs.on("chartAvg")); host.refresh() }),
                        Triple("vs $cmpName", comparing, { comparing = !comparing; host.refresh() }),
                    )
                    add(ctx.chipRow(tools).apply { setPadding(0, dp(10), 0, dp(2)) })
                    val help = when {
                        comparing && cmp == null -> "Cargando el $cmpName…"
                        comparing -> "Comparación en %: ${q.name} (en color) frente al $cmpName (en gris), desde el principio del periodo."
                        prefs.on("chartCandles") && prefs.on("chartAvg") -> "Velas: verde si cerró por encima de la apertura y roja si no. Medias móviles de 10 y 20 periodos."
                        prefs.on("chartCandles") -> "Velas: cada barra es un periodo; verde si cerró por encima de la apertura y roja si no."
                        prefs.on("chartAvg") -> "Medias móviles de 10 y 20 periodos: si el precio está por encima, la tendencia es alcista."
                        else -> "Desliza el dedo por la gráfica para ver el precio de cada momento."
                    }
                    add(ctx.note(help, 0.7f).pad(0, 6, 0, 0))
                } else {
                    add(ctx.text(when {
                        repo.workerBlocked && this@QuoteScreen.id !in prefs.pins -> "La gráfica no se puede ver ahora: el servidor está bloqueado (partidos de LaLiga). Prueba más tarde."
                        repo.offline -> "Sin conexión: la gráfica saldrá cuando haya internet."
                        else -> "Cargando la gráfica…"
                    }, 0.85f, color = Look.muted).apply {
                        gravity = Gravity.CENTER; minHeight = dp(170)
                    })
                }
            }
        }
        out += block("pin") { ctx ->
            ctx.button(if (pinned) "Fijado" else "Fijar en mi bolsa", if (pinned) Btn.OUTLINE else Btn.FILLED_OUTLINE, 0.9f,
                icon = if (pinned) R.drawable.ic_star_filled else R.drawable.ic_star) { togglePin(host, q.id, q.name) }
                .apply { contentDescription = if (pinned) "Fijado en tu bolsa. Toca para quitarlo" else "Fijar en mi bolsa" }
        }
        val stats = listOfNotNull(
            q.open?.let { "Apertura" to it }, "Cierre anterior" to q.prevClose,
            q.dayHigh?.let { "Máximo del día" to it }, q.dayLow?.let { "Mínimo del día" to it },
            q.yearHigh?.let { "Máximo del año" to it }, q.yearLow?.let { "Mínimo del año" to it },
        )
        out += block("stats") { ctx -> ctx.statGrid(stats.map { it.first to Fmt.num(it.second, q.decimals) }) }
        if (q.about.isNotEmpty()) out += block("about") { ctx ->
            ctx.card().apply {
                pad(16, 14)
                add(ctx.title("Qué es", 1.15f))
                add(ctx.text(q.about, 0.95f).apply { setLineSpacing(0f, 1.45f) }.pad(0, 6, 0, 0))
            }
        }
        val words = Fmt.norm(q.name).split(' ', '(', ')').filter { it.length > 3 }
        val econ = filteredNews(host).filter { it.section == "econ" }
        val related = econ.filter { n -> words.any { Fmt.norm(n.title).contains(it) } }.ifEmpty { econ.filter { it.tag == "Mercados" } }.take(3)
        if (related.isNotEmpty()) out += block("news") { ctx ->
            ctx.card().apply {
                add(ctx.title("Noticias relacionadas", 1.15f).pad(16, 14, 16, 6))
                related.forEach { n ->
                    add(ctx.line())
                    add(ctx.vbox(4).pad(16, 12).apply {
                        add(ctx.text(n.title, 1f, Weight.MEDIUM))
                        add(ctx.text(n.source + ", " + Fmt.ago(n.time), 0.75f, color = Look.muted))
                        onTap(n.title) { host.showNews(n.id) }
                    })
                }
            }
        }
        val pins = prefs.pins
        if (id in pins && pins.size > 1) {
            val i = pins.indexOf(id)
            val prev = pins[(i - 1 + pins.size) % pins.size]; val next = pins[(i + 1) % pins.size]
            val names = pinnedQuotes(host).associate { it.id to it.name }
            out += block("prevnext") { ctx ->
                ctx.hbox(8).apply {
                    add(ctx.button("‹ ${names[prev] ?: prev}", Btn.GLASS, 0.8f) { host.replace(Route(Route.VALOR, prev)) }.apply { contentDescription = "Valor anterior: ${names[prev] ?: prev}" }, 0, WRAP, 1f)
                    add(ctx.button("${names[next] ?: next} ›", Btn.GLASS, 0.8f) { host.replace(Route(Route.VALOR, next)) }.apply { contentDescription = "Valor siguiente: ${names[next] ?: next}" }, 0, WRAP, 1f)
                }
            }
        }
        // TODO(verificar): página de cada valor en Expansión; de momento, la portada de mercados.
        out += block("source") { ctx -> ctx.button("Ver más en Expansión", Btn.PRIMARY) { host.openUrl("https://www.expansion.com/mercados.html") } }
        return out
    }
}

fun togglePin(host: Host, id: String, name: String) {
    val p = host.prefs.pins
    val on = id in p
    host.prefs.pins = if (on) p - id else p + id
    host.say(if (on) "$name, quitado de tu bolsa." else "$name, fijado. Ya sale en tu bolsa y en la cinta de arriba.")
    host.restyle(false)
    host.refresh()
}

/** Rejilla de dos columnas: etiqueta pequeña y dato en negrita. */
fun android.content.Context.statGrid(items: List<Pair<String, String>>): View = card().apply {
    pad(16, 4)
    items.chunked(2).forEachIndexed { r, pair ->
        if (r > 0) add(line())
        val row = hbox(16)
        pair.forEach { (label, value) ->
            val cell = vbox(2).pad(0, 10)
            cell.add(text(label, 0.7f, color = Look.muted))
            cell.add(text(value, 0.95f, Weight.BOLD))
            cell.contentDescription = "$label: $value"
            cell.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            row.add(cell, 0, WRAP, 1f)
        }
        if (pair.size == 1) row.add(View(context), 0, 1, 1f)
        add(row)
    }
}

/** Fila con un nombre que abre algo y un botón a la derecha (Fijar/Quitar, Añadir/Quitar). */
private fun pickRow(key: String, index: Int, initials: String?, name: String, sub: String, right: Pair<String, Int>?, on: Boolean, button: String, buttonDesc: String,
                    open: Pair<String, () -> Unit>, toggle: () -> Unit): Row = block(key, gapDp = 8) { ctx ->
    ctx.hbox(4).apply {
        background = GlassDrawable(dpf(14f))
        pad(4, 4, 8, 4)
        val main = ctx.hbox(12).pad(10, 8)
        main.minimumHeight = dp(60)
        if (initials != null) main.add(ctx.text(initials, 0.75f, Weight.BOLD, 0xFFFFFFFF.toInt(), mono = true).apply {
            gravity = Gravity.CENTER
            background = thumbFor(key).apply { cornerRadius = dpf(24f) }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, dp(48), dp(48))
        val names = ctx.vbox(2)
        names.add(ctx.text(name, 1f, Weight.BOLD, lines = 1))
        if (sub.isNotEmpty()) names.add(ctx.text(sub, 0.7f, color = Look.muted, lines = 1))
        main.add(names, 0, WRAP, 1f)
        if (right != null) main.add(ctx.text(right.first, 0.8f, Weight.BOLD, right.second), WRAP, WRAP)
        main.onTap(open.first, open.second)
        add(main, 0, WRAP, 1f)
        add(ctx.text(button, 0.75f, Weight.BOLD, if (on) Look.ink else Look.bg).apply {
            gravity = Gravity.CENTER
            minHeight = dp(48); minWidth = dp(88)
            pad(12, 0)
            background = if (on) rounded(0, 12, Look.line, 2) else rounded(Look.ink, 12, Look.ink, 2)
            onTap(buttonDesc) { toggle() }
        }, WRAP, WRAP)
        Enter.row(this, index)
    }
}

// =====================================================================
// Mi bolsa: buscar y fijar
// =====================================================================

class PortfolioScreen(host: Host) : Screen(host) {
    override val title = "Mi bolsa"
    override val tab = 3
    private var query = ""
    private var kind = "todo"
    private val wait = Debounce()

    override fun rows(): List<Row> {
        val out = ArrayList<Row>()
        out += block("label", version = 1) { ctx -> ctx.text("Busca una empresa de EE. UU., un fondo o una divisa", 0.85f, color = Look.muted) }
        out += searchInput("q", "Por ejemplo: Coca-Cola", "Buscar valores") { t -> wait.run { query = t; host.refresh() } }
        val kinds = listOf("todo" to "Todo", "us" to "EE. UU.", "mat" to "Divisas")
        out += filterRow("kinds", kinds.map { (v, l) -> Triple(l, v == kind, { kind = v; host.refresh() }) })
        val quotes = pinnedQuotes(host).associateBy { it.id }
        val pins = prefs.pins
        out += block("pins-t", gapDp = 18) { ctx -> ctx.text("Fijados (${pins.size})", 0.85f, Weight.BOLD, Look.muted).apply { accessibilityHeading() } }
        pins.forEachIndexed { i, id ->
            val q = quotes[id]
            if (q != null && kind != "todo" && q.kind != kind) return@forEachIndexed
            val name = q?.name ?: id
            out += pickRow("pin:$id", i, null, name, q?.full?.substringAfter(" · ", q.full) ?: "", q?.let { Fmt.pct(it.pct) to Look.changeColor(it.pct) }, true,
                "Quitar", "Quitar $name de tu bolsa", (if (q != null) spokenQuote(q) + ". Ver el valor" else name) to { host.go(Route(Route.VALOR, id)) }) { togglePin(host, id, name) }
        }
        if (pins.isEmpty()) out += block("pins-none") { ctx -> ctx.note("Aún no has fijado ninguno.", 0.85f) }
        if (query.trim().length >= 2) {
            val res = repo.searchSymbols(query)
            out += block("res-t", gapDp = 18) { ctx -> ctx.text("Resultados", 0.85f, Weight.BOLD, Look.muted).apply { accessibilityHeading() } }
            when {
                res == null -> out += block("res-wait") { ctx -> ctx.note(if (repo.offline) "Sin conexión." else "Buscando…", 0.85f) }
                res.none { kind == "todo" || it.kind == kind } -> out += block("res-none") { ctx -> ctx.note("No hay valores con esa búsqueda.", 0.85f) }
                else -> res.filter { kind == "todo" || it.kind == kind }.forEachIndexed { i, h ->
                    val on = h.id in prefs.pins
                    out += pickRow("res:${h.id}", i, null, h.name, h.full, null, on, if (on) "Fijado" else "Fijar",
                        if (on) "Quitar ${h.name} de tu bolsa" else "Fijar ${h.name} en tu bolsa", "${h.name}. Ver el valor" to { host.go(Route(Route.VALOR, h.id)) }) { togglePin(host, h.id, h.name) }
                }
            }
        }
        out += block("note", gapDp = 14) { ctx -> ctx.note("Los fijados salen en tu bolsa y en la cinta de arriba, en este orden. La versión gratuita de Twelve Data solo da empresas y fondos de EE. UU. y divisas, con 15 minutos de retraso.") }
        return out
    }
}

// =====================================================================
// Canales de YouTube
// =====================================================================

class ChannelsScreen(host: Host) : Screen(host) {
    override val title = "Canales"
    override val tab = 2
    private var query = ""
    private val wait = Debounce(800)

    override fun rows(): List<Row> {
        val out = ArrayList<Row>()
        out += block("label", version = 1) { ctx -> ctx.text("Busca cualquier canal de YouTube", 0.85f, color = Look.muted) }
        out += searchInput("q", "Por ejemplo: Euroliga", "Buscar canales de YouTube") { t -> wait.run { query = t; host.refresh() } }
        if (query.trim().length >= 2) {
            out += block("res-t", gapDp = 18) { ctx -> ctx.text("Resultados", 0.85f, Weight.BOLD, Look.muted).apply { accessibilityHeading() } }
            val res = repo.searchChannels(query)
            when {
                res == null && repo.channelSearchFailed(query) && !repo.workerBlocked -> out += block("res-wait") { ctx -> ctx.note("No se ha podido buscar ahora mismo. Prueba otra vez en un rato.", 0.85f) }
                res == null && repo.workerBlocked -> out += block("res-wait") { ctx -> ctx.note("El buscador de canales no funciona ahora mismo: el servidor está bloqueado (pasa durante los partidos de LaLiga). Prueba más tarde. Tus canales y sus vídeos sí funcionan.", 0.85f) }
                res == null -> out += block("res-wait") { ctx -> ctx.note(if (repo.offline) "Sin conexión." else "Buscando…", 0.85f) }
                res.isEmpty() -> out += block("res-none") { ctx -> ctx.note("No hay canales con esa búsqueda.", 0.85f) }
                else -> res.forEachIndexed { i, c -> out += channelRow(c, i, "res") }
            }
        }
        val mine = prefs.channels
        out += block("mine-t", gapDp = 18) { ctx -> ctx.text("Mis canales (${mine.size})", 0.85f, Weight.BOLD, Look.muted).apply { accessibilityHeading() } }
        mine.forEachIndexed { i, c -> out += channelRow(c, i, "mine") }
        out += block("note", gapDp = 14) { ctx -> ctx.note("Los vídeos nuevos de tus canales salen en la pestaña Vídeos.") }
        return out
    }

    private fun channelRow(c: Channel, i: Int, prefix: String): Row {
        val on = prefs.channels.any { it.id == c.id }
        return pickRow("$prefix:${c.id}", i, Fmt.initials(c.name), c.name, c.sub, null, on, if (on) "Quitar" else "Añadir",
            if (on) "Quitar el canal ${c.name}" else "Añadir el canal ${c.name}",
            "${c.name}. Abrir en YouTube" to { host.openUrl("https://www.youtube.com/channel/" + c.id) }) {
            prefs.channels = if (on) prefs.channels.filter { it.id != c.id } else prefs.channels + c
            host.say(if (on) "Canal quitado." else "Añadido. Sus vídeos ya salen en Vídeos.")
            host.refresh()
        }
    }
}

// =====================================================================
// Jugadores
// =====================================================================

class PlayersScreen(host: Host) : Screen(host) {
    override val title = "Jugadores"
    override val tab = 1
    private var team = "baskonia"
    private var query = ""

    // La Euroliga solo da tres puestos (exteriores, aleros y pívots).
    private val groups = listOf(
        "Base/escolta" to "Bases y escoltas", "Alero/ala-pívot" to "Aleros y ala-pívots", "Pívot" to "Pívots",
        "Portero" to "Porteros", "Defensa" to "Defensas", "Centrocampista" to "Centrocampistas", "Delantero" to "Delanteros",
    )

    override fun rows(): List<Row> {
        val out = ArrayList<Row>()
        out += filterRow("team", listOf("baskonia" to "Baskonia", "alaves" to "Alavés").map { (v, l) -> Triple(l, v == team, { team = v; host.refresh() }) })
        out += searchInput("q", "Busca por nombre o posición", "Buscar jugadores") { query = it; host.refresh() }
        val q = Fmt.norm(query.trim())
        val all = allPlayers(host)
        val list = all.filter { p -> if (q.isEmpty()) p.team == team else Fmt.norm(p.name + " " + p.pos + " " + clubName(p)).contains(q) }
        groups.forEach { (pos, label) ->
            val inGroup = list.filter { it.pos == pos }
            if (inGroup.isEmpty()) return@forEach
            out += block("g:$pos", gapDp = 18) { ctx -> ctx.text(label, 0.85f, Weight.BOLD, Look.muted).apply { accessibilityHeading() } }
            out += block("l:$pos", gapDp = 8) { ctx ->
                ctx.card().apply {
                    inGroup.forEachIndexed { i, p ->
                        if (i > 0) add(ctx.line())
                        add(ctx.playerRow(host, p, i, star = true))
                    }
                }
            }
        }
        if (list.isEmpty()) out += block("none") { ctx ->
            ctx.emptyNote(when {
                all.isEmpty() && repo.offline -> "Sin conexión. Las plantillas saldrán en cuanto haya internet."
                all.isEmpty() -> "Cargando las plantillas…"
                else -> "No hay jugadores con esa búsqueda."
            })
        }
        val src = if (team == "baskonia") "Plantilla oficial de la Euroliga." else "Plantilla puesta a mano: la versión gratuita de football-data.org no la da."
        out += block("note", gapDp = 14) { ctx -> ctx.note("Toca la estrella para seguir a un jugador: saldrá en tu inicio. $src") }
        return out
    }
}

// =====================================================================
// Ficha de jugador
// =====================================================================

class PlayerScreen(host: Host, private val id: String) : Screen(host) {
    override val title = "Jugador"
    override val tab = 1

    override fun rows(): List<Row> {
        val p = allPlayers(host).firstOrNull { it.id == id } ?: return listOf(block("none") { ctx -> ctx.emptyNote(if (repo.offline) "Sin conexión." else "Cargando…") })
        val basket = p.team == "baskonia"
        val following = p.id in prefs.follow
        val out = ArrayList<Row>()
        out += block("head") { ctx ->
            ctx.card().apply {
                pad(16)
                val top = ctx.hbox(14)
                top.add(ctx.playerAvatar(host, p, 72, 1.2f), dp(72), dp(72))
                val names = ctx.vbox(2)
                names.add(ctx.title(p.name, 1.45f).apply { accessibilityHeading() })
                names.add(ctx.text(clubName(p) + " · " + p.pos, 0.8f, color = Look.muted))
                top.add(names, 0, WRAP, 1f)
                add(top)
                val b = ctx.button(if (following) "Siguiendo" else "Seguir a este jugador", if (following) Btn.OUTLINE else Btn.FILLED_OUTLINE, 0.9f, 52,
                    icon = if (following) R.drawable.ic_star_filled else R.drawable.ic_star) { toggleFollow(host, p) }
                b.contentDescription = if (following) "Siguiendo a ${p.name}. Toca para dejar de seguirlo" else "Seguir a ${p.name}"
                add(b, LinearLayout.LayoutParams.MATCH_PARENT, WRAP)
                (b.layoutParams as LinearLayout.LayoutParams).topMargin = dp(14)
            }
        }
        out += block("season-t", gapDp = 14) { ctx -> ctx.text(if (basket) "Euroliga, temporada 2026-27" else "Temporada 2026-27", 0.85f, Weight.BOLD, Look.muted).apply { accessibilityHeading() } }
        if (!basket) {
            out += block("free", gapDp = 8) { ctx -> ctx.emptyNote("Sin estadísticas: la versión gratuita de football-data.org no las da por jugador.") }
            return out
        }
        val s = repo.season(p.id)
        if (s == null) {
            val msg = when {
                repo.seasonMissing(p.id) -> "Todavía no ha jugado en la Euroliga esta temporada."
                repo.offline -> "Sin conexión. Sus números saldrán en cuanto haya internet."
                else -> "Cargando sus números…"
            }
            out += block("empty", gapDp = 8) { ctx -> ctx.emptyNote(msg) }
            return out
        }
        val (big, list) = basketStats(s)
        if (big.isNotEmpty()) out += block("big", gapDp = 8) { ctx ->
            ctx.card().apply {
                orientation = LinearLayout.HORIZONTAL
                pad(8, 14)
                big.forEach { (label, value) ->
                    val c = ctx.vbox(2).apply { gravity = Gravity.CENTER_HORIZONTAL }
                    c.add(ctx.title(value, 1.8f).apply { gravity = Gravity.CENTER }, WRAP, WRAP)
                    c.add(ctx.text(label, 0.7f, color = Look.muted).apply { gravity = Gravity.CENTER }, WRAP, WRAP)
                    c.contentDescription = "$value $label por partido"
                    c.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                    add(c, 0, WRAP, 1f)
                }
            }
        }
        if (list.isNotEmpty()) out += block("list") { ctx -> ctx.statGrid(list) }
        if (s.last.isNotEmpty()) out += block("last") { ctx ->
            ctx.card().apply {
                add(ctx.title("Últimos partidos", 1.15f).pad(16, 14, 16, 6))
                s.last.take(5).forEach { g ->
                    add(ctx.line())
                    val r = ctx.vbox(2).pad(16, 10)
                    val top = ctx.hbox(8)
                    top.add(ctx.text((if (g.home) "contra " else "en ") + g.rival, 1f, Weight.BOLD, lines = 1), 0, WRAP, 1f)
                    val res = if (g.us == null || g.them == null) "" else (if (g.us > g.them) "Ganado " else "Perdido ") + "${g.us}-${g.them}"
                    top.add(ctx.text(res, 0.8f, color = Look.muted), WRAP, WRAP)
                    r.add(top)
                    val line = gameLine(g.line)
                    if (line.isNotEmpty()) r.add(ctx.text(line, 0.8f))
                    r.contentDescription = (if (g.home) "Contra " else "En ") + g.rival + ". " + res + ". " + line.replace("·", ",")
                    r.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                    add(r)
                }
            }
        }
        out += block("note", gapDp = 10) { ctx -> ctx.note("Datos de la Euroliga. La ACB no permite usar las estadísticas de su web, así que la Liga Endesa no sale aquí.") }
        return out
    }

    private fun basketStats(s: Season): Pair<List<Pair<String, String>>, List<Pair<String, String>>> {
        val big = listOfNotNull(s["pts"]?.let { "puntos" to Fmt.one(it) }, s["reb"]?.let { "rebotes" to Fmt.one(it) }, s["ast"]?.let { "asistencias" to Fmt.one(it) })
        val list = listOfNotNull(
            s["games"]?.let { "Partidos" to Fmt.int(it) }, s["min"]?.let { "Minutos por partido" to Fmt.one(it) },
            s["val"]?.let { "Valoración" to Fmt.one(it) }, s["t2"]?.let { "Tiros de 2" to Fmt.int(it) + " %" },
            s["t3"]?.let { "Triples" to Fmt.int(it) + " %" }, s["ft"]?.let { "Tiros libres" to Fmt.int(it) + " %" },
            s["stl"]?.let { "Robos" to Fmt.one(it) }, s["blk"]?.let { "Tapones" to Fmt.one(it) },
            s["tov"]?.let { "Pérdidas" to Fmt.one(it) }, s["ptsTotal"]?.let { "Puntos totales" to Fmt.int(it) },
        )
        return big to list
    }

    private fun gameLine(l: Map<String, Double>): String {
        fun n(k: String) = l[k]?.let { Fmt.int(it) }
        return listOfNotNull(n("pts")?.let { "$it pts" }, n("reb")?.let { "$it reb" }, n("ast")?.let { "$it ast" }, n("min")?.let { "$it min" }, n("val")?.let { "val. $it" })
            .joinToString(" · ")
    }
}

// =====================================================================
// Fuentes de noticias de economía (buscador)
// =====================================================================

/** Acceso a las fuentes elegidas: «Fuentes de economía (2): Expansión, Cinco Días ›». */
fun android.content.Context.sourcesLink(host: Host): View {
    val chosen = com.imanol.studio.data.NewsFilter.ECON_SOURCES.filter { it.id in host.prefs.econSources }
    return hbox(14).apply {
        background = GlassDrawable(dpf(14f))
        minimumHeight = dp(64)
        pad(16, 12)
        val t = vbox(2)
        t.add(text("Fuentes de economía (${chosen.size})", 1f, Weight.BOLD))
        t.add(text(chosen.joinToString(", ") { it.name }.ifEmpty { "Ninguna elegida" }, 0.75f, color = Look.muted, lines = 2))
        add(t, 0, WRAP, 1f)
        add(text("›", 1.4f, Weight.BOLD, Look.muted), WRAP, WRAP)
        onTap("Elegir las fuentes de noticias de economía. Ahora: " + chosen.joinToString(", ") { it.name }) { host.go(Route(Route.FUENTES)) }
    }
}

class SourcesScreen(host: Host) : Screen(host) {
    override val title = "Fuentes"
    override val tab = 3
    private var query = ""

    override fun rows(): List<Row> {
        val out = ArrayList<Row>()
        val all = com.imanol.studio.data.NewsFilter.ECON_SOURCES
        out += block("label", version = 1) { ctx -> ctx.text("Periódicos de economía fiables de todo el mundo. Los que no están en español se traducen solos.", 0.85f, color = Look.muted).apply { setLineSpacing(0f, 1.35f) } }
        out += searchInput("q", "Busca por nombre, país o idioma", "Buscar fuentes de noticias") { query = it; host.refresh() }
        val q = Fmt.norm(query.trim())
        val langName = com.imanol.studio.data.NewsFilter.LANG_NAME
        fun matches(s: com.imanol.studio.data.NewsFilter.Source) = q.isEmpty() || Fmt.norm(s.name + " " + s.country + " " + (langName[s.lang] ?: "")).contains(q)
        val mine = prefs.econSources
        val chosen = all.filter { it.id in mine && matches(it) }
        val others = all.filter { it.id !in mine && matches(it) }
        out += block("mine-t", gapDp = 18) { ctx -> ctx.text("Mis fuentes (${mine.size})", 0.85f, Weight.BOLD, Look.muted).apply { accessibilityHeading() } }
        chosen.forEachIndexed { i, s -> out += sourceRow(s, i, true) }
        if (mine.isEmpty()) out += block("none") { ctx -> ctx.note("No tienes ninguna: en Economía no saldrán noticias.", 0.85f) }
        if (others.isNotEmpty()) {
            out += block("all-t", gapDp = 18) { ctx -> ctx.text(if (q.isEmpty()) "Más fuentes" else "Resultados", 0.85f, Weight.BOLD, Look.muted).apply { accessibilityHeading() } }
            others.forEachIndexed { i, s -> out += sourceRow(s, i, false) }
        }
        if (chosen.isEmpty() && others.isEmpty()) out += block("nores") { ctx -> ctx.note("No hay fuentes con esa búsqueda.", 0.85f) }
        return out
    }

    private fun sourceRow(s: com.imanol.studio.data.NewsFilter.Source, i: Int, on: Boolean): Row {
        val lang = com.imanol.studio.data.NewsFilter.LANG_NAME[s.lang] ?: s.lang
        val sub = s.country + if (s.lang == "es") " · en español" else " · en $lang, traducido"
        return pickRow("src:${s.id}:$on", i, Fmt.initials(s.name), s.name, sub, null, on, if (on) "Quitar" else "Añadir",
            if (on) "Quitar ${s.name}" else "Añadir ${s.name}", "${s.name}. $sub" to {}) {
            prefs.econSources = if (on) prefs.econSources - s.id else prefs.econSources + s.id
            host.say(if (on) "${s.name}, quitada." else "${s.name}, añadida. Sus noticias ya salen en Economía.")
            host.refresh()
        }
    }
}
