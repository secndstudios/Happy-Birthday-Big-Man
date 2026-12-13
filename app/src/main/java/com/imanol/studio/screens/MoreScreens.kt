package com.imanol.studio.screens

import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import com.imanol.studio.R
import com.imanol.studio.core.Fmt
import com.imanol.studio.data.LiveGame
import com.imanol.studio.data.NewsItem
import com.imanol.studio.ui.Btn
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
import com.imanol.studio.ui.button
import com.imanol.studio.ui.card
import com.imanol.studio.ui.cardHeader
import com.imanol.studio.ui.dp
import com.imanol.studio.ui.dpf
import com.imanol.studio.ui.hbox
import com.imanol.studio.ui.line
import com.imanol.studio.ui.note
import com.imanol.studio.ui.onTap
import com.imanol.studio.ui.pad
import com.imanol.studio.ui.segmented
import com.imanol.studio.ui.switchRow
import com.imanol.studio.ui.text
import com.imanol.studio.ui.title
import com.imanol.studio.ui.vbox

// =====================================================================
// Feliz cumpleaños
// =====================================================================

const val BIRTHDAY_MESSAGE =
    "Te he hecho esta app para que tengas todo lo tuyo en un solo sitio: el Baskonia, el Alavés, la NBA, tu bolsa y tu curso. " +
        "Sin anuncios, sin pagar nada y con la letra bien grande.\n\n" +
        "Gracias por todo, papá. Que cumplas muchos más, y que los celebremos viendo ganar al Baskonia."

class BirthdayScreen(host: Host) : Screen(host) {
    override val title = "Para ti"
    override val tab = 4
    override val topGapDp = 28

    override fun rows(): List<Row> = listOf(
        block("cumple") { ctx ->
            ctx.vbox(24).pad(8, 0).apply {
                add(ImageView(ctx).apply { setImageResource(R.drawable.logo); contentDescription = "Logotipo de Studio" }, dp(88), dp(88))
                add(ctx.title("Feliz cumpleaños, papá.", 2.2f).apply { accessibilityHeading() })
                // Borrador del mensaje: Imanol lo revisará.
                add(ctx.text(BIRTHDAY_MESSAGE, 1f, color = Look.muted).apply { setLineSpacing(0f, 1.4f) })
                add(ctx.text("Imanol", 1f, Weight.MEDIUM))
                add(ctx.button("Volver", Btn.PRIMARY, 1.05f, heightDp = 64) { host.back() })
            }
        },
    )
}

// =====================================================================
// Marcador en directo
// =====================================================================

class ScoreScreen(host: Host, private val gameId: String) : Screen(host) {
    override val title = "Marcador"
    override val tab = 1
    override val topGapDp = 0
    private var part = 0
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            host.refresh()
            handler.postDelayed(this, 30_000)
        }
    }

    private fun game(): LiveGame? {
        val games = repo.live().data
        return games.firstOrNull { it.id == gameId } ?: games.firstOrNull { it.status == "live" } ?: games.firstOrNull()
    }

    override fun onShow() {
        // Se actualiza cada 30 s mientras la pantalla está abierta y hay partido.
        if (game()?.status == "live") handler.postDelayed(tick, 30_000)
    }

    override fun onHide() = handler.removeCallbacks(tick)

    override fun rows(): List<Row> {
        val g = game() ?: return noGame()
        val football = g.sport == "football"
        val out = ArrayList<Row>()
        out += block("score", bleed = true) { ctx ->
            ctx.vbox(6).apply {
                background = GlassDrawable(dpf(0f))
                pad(16, 16, 16, 20)
                add(ctx.text("${g.comp}, ${g.round.lowercase(Fmt.ES)}", 0.8f))
                val st = ctx.hbox(8)
                if (g.status == "live") st.add(LiveDot(ctx), dp(10), dp(10))
                val status = when (g.status) { "live" -> "En directo, ${g.periodLabel}, ${g.clock}"; "final" -> "Final"; else -> "Aún no ha empezado" }
                st.add(ctx.text(status, 0.9f, Weight.MEDIUM), 0, WRAP, 1f)
                add(st)
                for (t in listOf(g.home, g.away)) {
                    val r = ctx.hbox(10)
                    ctx.crest(host, t.crest, 40)?.let { r.add(it, dp(40), dp(40)) }
                    r.add(ctx.title(t.name, 1.5f).apply { maxLines = 2 }, 0, WRAP, 1f)
                    r.add(ctx.title(t.score?.toString() ?: "–", 2.6f), WRAP, WRAP)
                    add(r)
                }
                contentDescription = "${g.comp}. $status. ${g.home.name} ${g.home.score ?: 0}, ${g.away.name} ${g.away.score ?: 0}"
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            }
        }
        // Pestañas: los jugadores solo salen si la fuente los da (Euroliga).
        val tabs = listOfNotNull(if (football) "Partes" else "Cuartos", "Estadísticas", if (g.players.isNotEmpty()) "Jugadores" else null, "Jugadas")
        if (part >= tabs.size) part = 0
        out += block("tabs") { ctx -> ctx.segmented(tabs, part, heightDp = 48) { part = it; host.refresh() } }
        val which = when (tabs[part]) { "Estadísticas" -> 1; "Jugadores" -> 3; "Jugadas" -> 2; else -> 0 }
        if (which == 3) {
            for ((side, team) in listOf("home" to g.home, "away" to g.away)) {
                val lines = g.players.filter { it.side == side }.sortedByDescending { it.pts }
                if (lines.isEmpty()) continue
                out += block("box-$side") { ctx ->
                    ctx.card().apply {
                        val head = ctx.hbox(10).pad(16, 14, 16, 6)
                        ctx.crest(host, team.crest, 28)?.let { head.add(it, dp(28), dp(28)) }
                        head.add(ctx.title(team.short, 1.15f), 0, WRAP, 1f)
                        head.add(ctx.text("pts · reb · ast · min", 0.7f, color = Look.muted), WRAP, WRAP)
                        add(head)
                        lines.forEach { l ->
                            add(ctx.line())
                            val r = ctx.hbox(8).pad(16, 10)
                            r.add(ctx.text(l.name, 0.95f, Weight.MEDIUM, lines = 1), 0, WRAP, 1f)
                            r.add(ctx.text("${l.pts} · ${l.reb} · ${l.ast} · ${l.min}'", 0.95f, Weight.BOLD, mono = true), WRAP, WRAP)
                            r.contentDescription = "${l.name}: ${l.pts} puntos, ${l.reb} rebotes, ${l.ast} asistencias, ${l.min} minutos"
                            r.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                            add(r)
                        }
                    }
                }
            }
        }
        if (which != 3) out += when (which) {
            0 -> block("periods") { ctx -> ctx.periodsCard(g, football) }
            1 -> block("stats") { ctx ->
                ctx.card().apply {
                    pad(14, 4)
                    val head = ctx.hbox().pad(0, 10)
                    head.add(ctx.text(g.home.short, 0.8f, color = Look.muted), 0, WRAP, 1f)
                    head.add(ctx.text(g.away.short, 0.8f, color = Look.muted).apply { gravity = Gravity.END }, 0, WRAP, 1f)
                    add(head)
                    g.stats.forEach { s ->
                        add(ctx.line())
                        val r = ctx.hbox().pad(0, 10)
                        r.add(ctx.text(s.home, 0.95f), 0, WRAP, 1f)
                        r.add(ctx.text(s.label, 0.8f, color = Look.muted).apply { gravity = Gravity.CENTER }, 0, WRAP, 2f)
                        r.add(ctx.text(s.away, 0.95f, Weight.BOLD).apply { gravity = Gravity.END }, 0, WRAP, 1f)
                        r.contentDescription = "${s.label}: ${g.home.short} ${s.home}, ${g.away.short} ${s.away}"
                        r.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                        add(r)
                    }
                }
            }
            else -> block("plays") { ctx ->
                ctx.card().apply {
                    pad(14, 4)
                    g.plays.forEachIndexed { i, p ->
                        if (i > 0) add(ctx.line())
                        val r = ctx.hbox(12).pad(0, 12)
                        r.gravity = Gravity.TOP
                        r.add(ctx.text(p.t, 0.95f, color = Look.muted), dp(56), WRAP)
                        r.add(ctx.text(p.text, 0.95f), 0, WRAP, 1f)
                        add(r)
                    }
                }
            }
        }
        val upd = repo.live()
        val delay = if (g.sport == "football") " El fútbol llega con unos minutos de retraso (versión gratuita)." else ""
        out += block("note") { ctx -> ctx.note("Se actualiza solo cada 30 segundos. " + updatedNote(host, upd.updated) + delay) }
        out += block("radio") { ctx -> ctx.button("Escucharlo gratis en la radio", Btn.PRIMARY) { openRadio(host) } }
        return out
    }

    private fun android.content.Context.periodsCard(g: LiveGame, football: Boolean): View = card().apply {
        pad(14, 10)
        val n = if (football) 2 else maxOf(4, g.periods.size)
        fun row(cells: List<String>, bold: Boolean, muted: Boolean): View = hbox().apply {
            pad(0, 8)
            cells.forEachIndexed { i, c ->
                val t = text(c, if (muted) 0.8f else 0.95f, if (bold && i == cells.lastIndex) Weight.BOLD else Weight.REGULAR, if (muted) Look.muted else Look.ink)
                t.gravity = if (i == 0) Gravity.START else Gravity.CENTER
                add(t, 0, WRAP, if (i == 0) 2.2f else 1f)
            }
        }
        add(row(listOf("Equipo") + (1..n).map { it.toString() } + "Total", bold = false, muted = true))
        for ((side, t) in listOf(0 to g.home, 1 to g.away)) {
            val cells = (0 until n).map { i -> g.periods.getOrNull(i)?.let { p -> (if (side == 0) p.first else p.second)?.toString() } ?: "–" }
            add(row(listOf(t.short) + cells + (t.score?.toString() ?: "–"), bold = true, muted = false))
        }
    }

    private fun noGame(): List<Row> = listOf(
        block("none") { ctx ->
            ctx.card().apply {
                pad(16)
                add(ctx.title("Ahora no hay partido"))
                add(ctx.text("Cuando jueguen el Baskonia o el Alavés, aquí verás el marcador en directo.", 0.95f, color = Look.muted).pad(0, 6, 0, 0))
            }
        },
        block("next") { ctx -> ctx.fixturesCard(host, "baskonia", "Próximos del Baskonia", 2) },
        block("next2") { ctx -> ctx.fixturesCard(host, "alaves", "Próximos del Alavés", 2) },
    )
}

/** Radio Vitoria (EITB), en directo y gratis. Dirección confirmada por Imanol. */
const val RADIO_URL = "https://www.eitb.eus/multimedia/radioplayer1/radio-vitoria/index.html"

fun openRadio(host: Host) = host.openUrl(RADIO_URL)

// =====================================================================
// Partidos y cómo verlos gratis
// =====================================================================

class MatchesScreen(host: Host) : Screen(host) {
    override val title = "Partidos"
    override val tab = 1

    override fun rows(): List<Row> {
        val nextAlaLiga = repo.fixtures().data.firstOrNull { it.team == "alaves" && it.comp == "LaLiga" && it.time > System.currentTimeMillis() }
        val laligaNote = when (nextAlaLiga?.freeTv) {
            true -> "¡Esta jornada es el del Alavés!"
            false -> "El próximo partido del Alavés no es el que dan en abierto."
            null -> "Aún no se sabe qué partido dan en abierto esta jornada."
        }
        val ways = listOf(
            Triple("El marcador de esta app", "Resultado, cuartos y jugada a jugada en directo.") { host.go(Route(Route.MARCADOR)) },
            // Datos del encargo (comprobados por Imanol a 13-12-2026).
            Triple("Baskonia en ETB", "5 partidos de la Liga Endesa 2026-27 en abierto, en la tele y en kirolakeitb.eus.") {
                host.openUrl("https://kirolakeitb.eus/") // TODO(verificar): dirección exacta de la emisión en directo.
            },
            Triple("Partido gratis de cada jornada ACB", "En la app de DAZN, solo con registro, sin pagar. No siempre es el del Baskonia.", null),
            Triple("LaLiga en abierto", "Un partido por jornada en Teledeporte. $laligaNote", null),
            Triple("Radio Vitoria", "Los partidos en directo y gratis, por internet. Toca para escucharla.") { openRadio(host) },
            Triple("Resúmenes en YouTube", "Los canales oficiales suben los resúmenes gratis. Los tienes en Vídeos.") { host.tab(2) },
        )
        val out = ArrayList<Row>()
        out += block("cal-t") { ctx -> ctx.title("Calendario").apply { accessibilityHeading() } }
        out += block("cal-b") { ctx -> ctx.fixturesCard(host, "baskonia", "Baskonia", 5) }
        out += block("cal-a") { ctx -> ctx.fixturesCard(host, "alaves", "Alavés", 5) }
        out += block("free-t", gapDp = 24) { ctx ->
            ctx.vbox(2).apply {
                add(ctx.title("Cómo seguirlos gratis").apply { accessibilityHeading() })
                add(ctx.note("Solo opciones gratuitas y legales."))
            }
        }
        ways.forEachIndexed { i, (name, where, go) ->
            out += block("way$i", gapDp = 10) { ctx ->
                ctx.vbox(4).apply {
                    background = GlassDrawable(dpf(14f))
                    minimumHeight = dp(64)
                    pad(14, 12)
                    add(ctx.text(name, 1f, Weight.BOLD))
                    add(ctx.text(where, 0.8f, color = Look.muted).apply { setLineSpacing(0f, 1.35f) })
                    if (go != null) onTap("$name. $where", go)
                }
            }
        }
        return out
    }
}

// =====================================================================
// Lector
// =====================================================================

fun findNews(host: Host, id: String): NewsItem? =
    host.repo.news().data.firstOrNull { it.id == id }
        ?: host.prefs.saved().filterIsInstance<com.imanol.studio.core.Prefs.Saved.News>().firstOrNull { it.id == id }?.item

class ReaderScreen(host: Host, private val id: String) : Screen(host) {
    override val title = "Noticia"
    override val tab = 0
    override val topGapDp = 20

    override fun rows(): List<Row> {
        val n = findNews(host, id) ?: return listOf(block("gone") { ctx -> ctx.emptyNote("Esta noticia ya no está disponible.") })
        val k = prefs.readerScale
        val saved = prefs.isSaved(n.id)
        return listOf(
            block("art") { ctx ->
                ctx.vbox(12).pad(2, 0).apply {
                    add(ctx.text(n.tag, 0.8f * k, Weight.BOLD, Look.muted))
                    add(ctx.title(n.title, 1.6f * k).apply { setLineSpacing(0f, 1.1f); accessibilityHeading() })
                    add(ctx.text(n.source + ", " + Fmt.ago(n.time), 0.8f * k, color = Look.muted))
                    val actions = ctx.hbox(8)
                    actions.add(ctx.button(if (saved) "Guardado" else "Guardar", Btn.GLASS, 0.8f, 48) {
                        val now = prefs.toggleSaved(n)
                        host.say(if (now) "Guardado. Lo tienes en Más, Guardados." else "Quitado de Guardados.")
                        host.refresh()
                    }, WRAP, WRAP)
                    actions.add(ctx.button("Compartir", Btn.GLASS, 0.8f, 48) { host.share(n.title, n.link) }, WRAP, WRAP)
                    actions.add(ctx.button("A−", Btn.GLASS, 0.8f, 48) { prefs.readerScale = (k - 0.15f).coerceAtLeast(0.85f); host.refresh() }
                        .apply { contentDescription = "Letra más pequeña" }, WRAP, WRAP)
                    actions.add(ctx.button("A+", Btn.GLASS, 1f, 48) { prefs.readerScale = (k + 0.15f).coerceAtMost(1.6f); host.refresh() }
                        .apply { contentDescription = "Letra más grande" }, WRAP, WRAP)
                    add(android.widget.HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false; addView(actions) })
                    // Nunca se copia el texto de la noticia: solo el titular y el enlace.
                    add(ctx.text("Studio solo enseña el titular. Para leer la noticia entera, ábrela en la web de ${n.source.ifEmpty { "la fuente" }}.", 1.05f * k)
                        .apply { setLineSpacing(0f, 1.5f) })
                    add(ctx.button("Abrir en la web original", Btn.PRIMARY) { host.openUrl(n.link) })
                }
            },
        )
    }
}

// =====================================================================
// Buscar
// =====================================================================

class SearchScreen(host: Host) : Screen(host) {
    override val title = "Buscar"
    override val tab = 0
    private var query = ""

    override fun rows(): List<Row> {
        val out = ArrayList<Row>()
        out += block("label", version = 1) { ctx -> ctx.text("Busca en todas las noticias", 0.85f, color = Look.muted) }
        out += searchInput("q", "Por ejemplo: Baskonia", "Buscar en las noticias") { query = it; host.refresh() }
        val q = Fmt.norm(query.trim())
        val found = if (q.isEmpty()) emptyList() else filteredNews(host).filter { Fmt.norm(it.title + " " + it.tag + " " + (it.team ?: "") + " " + it.source).contains(q) }
        found.forEachIndexed { i, n ->
            out += block("r:${n.id}", gapDp = 10) { ctx ->
                ctx.vbox(4).apply {
                    background = GlassDrawable(dpf(14f))
                    pad(14, 12)
                    add(ctx.text(n.tag, 0.75f, Weight.BOLD, Look.muted))
                    add(ctx.text(n.title, 1f, Weight.MEDIUM))
                    onTap("${n.tag}. ${n.title}") { host.showNews(n.id) }
                    com.imanol.studio.ui.Enter.row(this, i)
                }
            }
        }
        val msg = when {
            q.isEmpty() -> "Escribe una palabra y verás las noticias que la tienen."
            found.isEmpty() -> "No hay noticias con «${query.trim()}»."
            found.size == 1 -> "1 noticia."
            else -> "${found.size} noticias."
        }
        out += block("msg") { ctx -> ctx.note(msg, 0.85f).pad(4, 4) }
        return out
    }
}

// =====================================================================
// Guardados
// =====================================================================

class SavedScreen(host: Host) : Screen(host) {
    override val title = "Guardados"
    override val tab = 4

    override fun rows(): List<Row> {
        val list = prefs.saved()
        if (list.isEmpty()) return listOf(block("empty") { ctx -> ctx.emptyNote("Todavía no has guardado nada. Toca «Guardar» en cualquier noticia y aparecerá aquí.") })
        return list.map {
            when (it) {
                is com.imanol.studio.core.Prefs.Saved.News -> newsRow(host, it.item)
                is com.imanol.studio.core.Prefs.Saved.Clip -> videoRow(host, it.video)
            }
        }
    }
}

// =====================================================================
// Ajustes
// =====================================================================

class SettingsScreen(host: Host) : Screen(host) {
    override val title = "Ajustes"
    override val tab = 4

    private class T(val key: String, val label: String, val sub: String? = null, val effect: Effect = Effect.NONE)
    private enum class Effect { NONE, RECREATE, RESTYLE }

    private val groups = listOf(
        "Mis equipos" to listOf(T("favB", "Baskonia", "Marcador en directo y noticias primero"), T("favA", "Deportivo Alavés", "Próximo partido en el inicio")),
        "Avisos" to listOf(
            T("aStart", "Empieza un partido", "Del Baskonia o del Alavés"), T("aFinal", "Resultado final"),
            T("aQuarter", "Al final de cada cuarto o parte"), T("aBreaking", "Noticias de última hora"),
            T("aMarket", "Bolsa: movimientos fuertes", "Si un valor fijado sube o baja más de un 2 %"),
            T("aPlayer", "Mis jugadores", "Sus números al acabar cada partido"),
        ),
        "Qué se ve en el inicio" to listOf(
            T("hLive", "Marcador y próximo partido"), T("hPlayers", "Mis jugadores"),
            T("ticker", "Cinta de bolsa arriba del todo", "Se mueve sola; tócala para pararla", Effect.RESTYLE),
            T("hMarkets", "Bolsa"), T("hTiles", "Atajos"), T("hLatest", "Lo último"), T("hQuote", "Frase del día"),
        ),
        "Fuentes de noticias" to listOf(
            T("sP", "Piratas del Basket"), T("sAcb", "ACB"), T("sEl", "Euroliga"), T("sNba", "NBA en español"),
            T("sExp", "Expansión"), T("sCd", "Cinco Días"), T("sBbc", "BBC Mundo"),
            T("noPol", "Ocultar política española", "En la sección de economía"),
        ),
        "Barra de pestañas" to listOf(T("navNames", "Nombres bajo los iconos", "Por si algún icono no se entiende", Effect.RESTYLE)),
        "Datos y velocidad" to listOf(
            T("anim", "Animaciones", "Movimientos suaves al cambiar de pantalla y al tocar", Effect.RESTYLE),
            T("glass", "Efecto cristal", "Transparencias y desenfoque. Quítalo si el móvil va lento", Effect.RECREATE),
            T("saver", "Modo ahorro", "Sin imágenes: va más rápido"),
            T("wifi", "Vídeos solo con wifi"),
        ),
    )

    override fun rows(): List<Row> {
        val out = ArrayList<Row>()
        fun header(key: String, label: String, gap: Int = 22) {
            out += block("h:$key", gapDp = gap, version = label) { ctx -> ctx.text(label, 0.85f, Weight.BOLD, Look.muted).apply { accessibilityHeading() } }
        }
        fun choice(key: String, labels: List<String>, sel: Int, pick: (Int) -> Unit) {
            out += block("c:$key", gapDp = 8) { ctx -> ctx.segmented(labels, sel) { pick(it) } }
        }
        header("size", "Tamaño de la letra", 0)
        choice("size", listOf("Grande", "Muy grande", "Enorme"), prefs.size) { if (it != prefs.size) { prefs.size = it; host.restyle(true) } }
        header("theme", "Tema")
        choice("theme", listOf("Claro", "Oscuro"), if (prefs.dark) 1 else 0) { val d = it == 1; if (d != prefs.dark) { prefs.dark = d; host.restyle(true) } }
        header("chg", "Cambio en la bolsa")
        choice("chg", listOf("En %", "En puntos"), if (prefs.changeInPoints) 1 else 0) { prefs.changeInPoints = it == 1; host.restyle(false); host.refresh() }
        header("refresh", "Actualizar las noticias")
        val mins = listOf(15, 30, 60)
        choice("refresh", listOf("Cada 15 min", "Cada 30 min", "Cada hora"), mins.indexOf(prefs.refreshMinutes).coerceAtLeast(0)) { prefs.refreshMinutes = mins[it]; host.refresh() }
        groups.forEach { (g, items) ->
            header(g, g)
            items.forEach { t ->
                out += block("t:${t.key}", gapDp = 8, version = "fija") { ctx ->
                    ctx.switchRow(t.label, t.sub, prefs.on(t.key)) { on ->
                        prefs.set(t.key, on)
                        if (t.key.startsWith("a") && t.key != "anim") Thread { com.imanol.studio.alerts.Alerts.setup(ctx.applicationContext, prefs) }.start()
                        when (t.effect) {
                            Effect.RECREATE -> host.restyle(true)
                            Effect.RESTYLE -> host.restyle(false)
                            Effect.NONE -> {}
                        }
                    }
                }
            }
        }
        out += block("footer", gapDp = 24) { ctx -> ctx.note("Studio 1.0. Un regalo de Imanol. Los cambios se guardan solos.").apply { setLineSpacing(0f, 1.5f) } }
        return out
    }
}

