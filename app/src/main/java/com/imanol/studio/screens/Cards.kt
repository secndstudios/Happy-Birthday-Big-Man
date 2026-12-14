package com.imanol.studio.screens

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.imanol.studio.R
import com.imanol.studio.core.Fmt
import com.imanol.studio.data.NewsItem
import com.imanol.studio.data.Player
import com.imanol.studio.data.Quote
import com.imanol.studio.data.Video
import com.imanol.studio.ui.Btn
import com.imanol.studio.ui.Countdown
import com.imanol.studio.ui.Enter
import com.imanol.studio.ui.Images
import com.imanol.studio.ui.LineChartView
import com.imanol.studio.ui.Look
import com.imanol.studio.ui.MATCH
import com.imanol.studio.ui.Row
import com.imanol.studio.ui.WRAP
import com.imanol.studio.ui.Weight
import com.imanol.studio.ui.add
import com.imanol.studio.ui.avatar
import com.imanol.studio.ui.button
import com.imanol.studio.ui.card
import com.imanol.studio.ui.cardHeader
import com.imanol.studio.ui.changePill
import com.imanol.studio.ui.dp
import com.imanol.studio.ui.hbox
import com.imanol.studio.ui.icon
import com.imanol.studio.ui.line
import com.imanol.studio.ui.link
import com.imanol.studio.ui.note
import com.imanol.studio.ui.onTap
import com.imanol.studio.ui.pad
import com.imanol.studio.ui.text
import com.imanol.studio.ui.vbox

/** Colores de las miniaturas de ejemplo (en la fase 3 serán las imágenes reales). */
private val THUMBS = intArrayOf(
    0xFF1D4ED8.toInt(), 0xFF9333EA.toInt(), 0xFFB91C1C.toInt(), 0xFFF59E0B.toInt(), 0xFF047857.toInt(),
    0xFF22D3EE.toInt(), 0xFFEA580C.toInt(), 0xFFFACC15.toInt(), 0xFF1E3A8A.toInt(), 0xFFEF4444.toInt(),
)

fun thumbFor(key: String): GradientDrawable {
    val i = (key.hashCode() and 0x7fffffff) % 5
    return GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(THUMBS[i * 2], THUMBS[i * 2 + 1]))
}

// ---------- Tarjeta de noticia o vídeo (fila reciclable) ----------

private class FeedHolder(
    val thumb: FrameLayout,
    val image: ImageView,
    val play: ImageView,
    val tag: TextView,
    val title: TextView,
    val meta: TextView,
    val body: LinearLayout,
    val save: TextView,
    val share: TextView,
)

private fun makeFeedCard(ctx: Context): View {
    val c = ctx.card()
    val image = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
    val play = ImageView(ctx).apply { setImageResource(R.drawable.ic_play); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
    val thumb = FrameLayout(ctx).apply {
        addView(image, FrameLayout.LayoutParams(MATCH, MATCH))
        addView(play, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
    }
    c.add(thumb, MATCH, dp(150))
    val body = ctx.vbox(4).pad(16, 12, 16, 4)
    val tag = ctx.text("", 0.75f, Weight.BOLD, Look.muted)
    val title = ctx.text("", 1.05f, Weight.MEDIUM)
    val meta = ctx.text("", 0.75f, color = Look.muted)
    body.add(tag); body.add(title); body.add(meta)
    c.add(body)
    val actions = ctx.hbox(4).pad(8, 0, 8, 8)
    val save = ctx.link("Guardar") {}
    val share = ctx.link("Compartir") {}.apply { setTextColor(Look.muted) }
    actions.add(save, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    actions.add(share, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    c.add(actions)
    c.tag = FeedHolder(thumb, image, play, tag, title, meta, body, save, share)
    return c
}

fun newsRow(host: Host, n: NewsItem): Row = Row(
    key = "news:" + n.id, kind = "feed", enter = true, make = ::makeFeedCard,
    bind = { v ->
        val h = v.tag as FeedHolder
        // Con «Modo ahorro» nunca se cargan imágenes.
        val img = n.image
        if (img != null && !host.prefs.on("saver")) {
            h.thumb.visibility = View.VISIBLE
            h.thumb.background = thumbFor(n.sourceId)
            h.play.visibility = View.GONE
            Images.load(h.image, img, dp(360))
            h.thumb.onTap("${n.tag}. ${n.title}. Abrir") { host.showNews(n.id) }
        } else h.thumb.visibility = View.GONE
        h.tag.text = n.tag
        h.title.text = n.title
        val untranslated = n.lang != "es" && n.original == null
        h.meta.text = listOf(n.source, Fmt.ago(n.time)).filter { it.isNotEmpty() }.joinToString(", ") +
            (if (untranslated) " · en " + (com.imanol.studio.data.NewsFilter.LANG_NAME[n.lang] ?: n.lang) else "")
        h.body.onTap("${n.tag}. ${n.title}. ${n.source}. Abrir") { host.showNews(n.id) }
        bindSave(host, h.save, host.prefs.isSaved(n.id)) { host.prefs.toggleSaved(n) }
        h.share.onTap("Compartir: ${n.title}") { host.share(n.title, n.link) }
    },
)

fun videoRow(host: Host, v: Video): Row = Row(
    key = "video:" + v.id, kind = "feed", enter = true, make = ::makeFeedCard,
    bind = { view ->
        val h = view.tag as FeedHolder
        val saver = host.prefs.on("saver")
        h.thumb.visibility = if (saver) View.GONE else View.VISIBLE
        h.thumb.background = thumbFor(v.channelId)
        h.play.visibility = View.VISIBLE
        if (!saver) v.thumb?.let { Images.load(h.image, it, dp(360)) } ?: h.image.setImageDrawable(null)
        h.thumb.onTap((if (v.short) "Ver el short: " else "Ver el vídeo: ") + v.title) { host.openVideo(v) }
        h.tag.text = if (v.short) v.channel + " · Short" else v.channel
        h.title.text = v.title
        h.meta.text = "YouTube, " + Fmt.ago(v.time)
        h.body.onTap("${v.channel}. ${v.title}. Ver el vídeo") { host.openVideo(v) }
        bindSave(host, h.save, host.prefs.isSaved(v.id)) { host.prefs.toggleSaved(v) }
        h.share.onTap("Compartir: ${v.title}") { host.share(v.title, "https://www.youtube.com/watch?v=" + v.id) }
    },
)

private fun bindSave(host: Host, t: TextView, saved: Boolean, toggle: () -> Boolean) {
    t.text = if (saved) "Guardado" else "Guardar"
    t.setTextColor(if (saved) Look.ink else Look.muted)
    t.onTap(if (saved) "Quitar de Guardados" else "Guardar") {
        val now = toggle()
        host.say(if (now) "Guardado. Lo tienes en Más, Guardados." else "Quitado de Guardados.")
        host.refresh()
    }
}

// ---------- Bolsa ----------

fun changeText(q: Quote, inPoints: Boolean): String = if (inPoints) Fmt.signed(q.change, q.decimals) else Fmt.pct(q.pct)

fun spokenQuote(q: Quote): String = q.name + ", " + Fmt.price(q.price, q.decimals, q.currency) + ", " + Fmt.pctSpoken(q.pct)

/** Logotipo redondo del valor; si no tiene (fondos, divisas), sus iniciales. */
fun Context.quoteLogo(host: Host, q: Quote, sizeDp: Int = 38): View {
    val url = if (host.prefs.on("saver")) null else host.repo.logo(q.id)
    if (url == null) return text(Fmt.initials(q.name).ifEmpty { q.symbol.take(2) }, 0.7f, Weight.BOLD, mono = true).apply {
        gravity = Gravity.CENTER
        background = com.imanol.studio.ui.rounded(Look.avatarBg, sizeDp / 2)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    return ImageView(this).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        background = com.imanol.studio.ui.rounded(0xFFFFFFFF.toInt(), sizeDp / 2)
        clipToOutline = true
        setPadding(dp(5), dp(5), dp(5), dp(5))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        Images.load(this, url, dp(sizeDp * 2), alpha = true)
    }
}

fun Context.quoteRow(host: Host, q: Quote, index: Int): View = hbox(10).apply {
    minimumHeight = dp(68)
    pad(14, 10)
    add(quoteLogo(host, q), dp(38), dp(38))
    val names = vbox(2)
    names.add(text(q.name, 1f, Weight.BOLD, lines = 1))
    names.add(text(q.full.substringAfter(" · ", q.full), 0.65f, color = Look.muted, lines = 1))
    add(names, 0, WRAP, 1f)
    // Minigráfica del día que se dibuja al aparecer (de la copia: no gasta consultas).
    val line = host.repo.daySeries(q.id)
    if (line != null && line.size > 1) add(LineChartView(context).apply {
        area = true; strokeDp = 2f; padDp = 3f
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        set(line, Look.changeColor(q.pct), animate = true)
    }, dp(56), dp(32))
    val right = vbox(4).apply { gravity = Gravity.END }
    right.add(text(Fmt.price(q.price, q.decimals, q.currency), 0.9f, Weight.BOLD).apply { gravity = Gravity.END }, WRAP, WRAP)
    right.add(changePill(changeText(q, host.prefs.changeInPoints), q.pct), WRAP, WRAP)
    (right.getChildAt(0).layoutParams as LinearLayout.LayoutParams).gravity = Gravity.END
    (right.getChildAt(1).layoutParams as LinearLayout.LayoutParams).gravity = Gravity.END
    add(right, WRAP, WRAP)
    onTap(spokenQuote(q) + ". Ver el valor") { host.go(Route(Route.VALOR, q.id)) }
    Enter.row(this, index)
}

fun pinnedQuotes(host: Host): List<Quote> = host.repo.quotes().data

fun marketNote(host: Host): String {
    val t = host.repo.quotes()
    if (t.updated <= 0) return if (host.repo.offline) "Sin conexión" else "Cargando…"
    return "Datos de " + Fmt.ago(t.updated) + ", con 15 min de retraso"
}

/** Tarjeta «Bolsa». En el inicio enseña 4 filas; en Economía, todas. */
fun Context.marketsCard(host: Host, limit: Int): View {
    val c = card()
    val pins = pinnedQuotes(host)
    c.add(cardHeader("Bolsa", note(marketNote(host), 0.65f).apply { gravity = Gravity.END }))
    pins.take(limit).forEachIndexed { i, q -> c.add(line()); c.add(quoteRow(host, q, i)) }
    if (pins.isEmpty()) {
        c.add(line())
        val msg = when {
            host.prefs.pins.isEmpty() -> "No tienes ningún valor fijado. Toca «Buscar y fijar» para añadir los que quieras."
            host.repo.offline -> "Sin conexión. La bolsa saldrá en cuanto haya internet."
            else -> "Cargando la bolsa…"
        }
        c.add(text(msg, 0.85f, color = Look.muted).pad(14, 12))
    }
    c.add(line())
    val buttons = hbox()
    if (pins.size > limit && limit < Int.MAX_VALUE) {
        buttons.add(button("Ver mis ${pins.size} valores", Btn.GHOST, 0.8f) { host.tab(3) }, 0, WRAP, 1f)
        buttons.add(View(this).apply { setBackgroundColor(Look.line) }, 1, dp(56))
    }
    buttons.add(button("Buscar y fijar", Btn.GHOST, 0.8f, icon = R.drawable.ic_search) { host.go(Route(Route.MI_BOLSA)) }, 0, WRAP, 1f)
    c.add(buttons)
    return c
}

// ---------- Mis jugadores ----------

data class Headline(val value: String, val label: String)

/** El dato principal de un jugador: puntos por partido, goles o porterías a cero. */
fun headline(host: Host, p: Player): Headline? {
    // Alavés: el plan gratis de football-data.org no da estadísticas por jugador.
    if (p.team != "baskonia") return null
    val s = host.repo.season(p.id) ?: return null
    return s["pts"]?.let { Headline(Fmt.one(it), "puntos") }
}

fun allPlayers(host: Host): List<Player> = host.repo.teams().flatMap { it.players }

fun clubName(p: Player) = if (p.team == "baskonia") "Baskonia" else "Alavés"

fun Context.playerRow(host: Host, p: Player, index: Int, star: Boolean): View = hbox(12).apply {
    minimumHeight = dp(68)
    pad(14, 10, if (star) 4 else 14, 10)
    add(playerAvatar(host, p, 44), dp(44), dp(44))
    val names = vbox(2)
    names.add(text(p.name, 1f, Weight.BOLD, lines = 1))
    names.add(text(clubName(p) + " · " + p.pos, 0.7f, color = Look.muted, lines = 1))
    add(names, 0, WRAP, 1f)
    val h = headline(host, p)
    if (h != null) {
        val big = vbox().apply { gravity = Gravity.END }
        big.add(text(h.value, 1.15f, Weight.BOLD, mono = true).apply { gravity = Gravity.END }, WRAP, WRAP)
        big.add(text(h.label, 0.65f, color = Look.muted).apply { gravity = Gravity.END }, WRAP, WRAP)
        add(big, WRAP, WRAP)
    }
    val label = p.name + ", " + clubName(p) + ", " + p.pos + (if (h != null) ", ${h.value} ${h.label}" else "") + ". Ver estadísticas"
    onTap(label) { host.go(Route(Route.JUGADOR, p.id)) }
    if (star) {
        val on = p.id in host.prefs.follow
        add(context.icon(if (on) R.drawable.ic_star_filled else R.drawable.ic_star, 48).apply {
            setPadding(dp(12), dp(12), dp(12), dp(12))
            onTap(if (on) "Dejar de seguir a ${p.name}" else "Seguir a ${p.name}") { toggleFollow(host, p) }
        }, dp(48), dp(48))
    }
    Enter.row(this, index)
}

/** Foto si la fuente la da (y no hay «Modo ahorro»); si no, iniciales. */
fun Context.playerAvatar(host: Host, p: Player, sizeDp: Int, em: Float = 0.75f): View {
    val photo = p.photo
    if (photo == null || host.prefs.on("saver")) return avatar(p.name, sizeDp, em)
    return ImageView(this).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        background = com.imanol.studio.ui.rounded(Look.avatarBg, sizeDp / 2)
        clipToOutline = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        // Las fotos son recortes con fondo transparente: se cargan con transparencia.
        Images.load(this, photo, dp(sizeDp * 2), alpha = true)
    }
}

fun toggleFollow(host: Host, p: Player) {
    val f = host.prefs.follow
    val on = p.id in f
    host.prefs.follow = if (on) f - p.id else f + p.id
    host.say(if (on) "Ya no sigues a ${p.name}." else "Siguiendo a ${p.name}. Sale en tu inicio.")
    host.refresh()
}

fun Context.myPlayersCard(host: Host): View {
    val c = card()
    c.add(cardHeader("Mis jugadores", link("Ver todos ›") { host.go(Route(Route.JUGADORES)) }))
    val byId = allPlayers(host).associateBy { it.id }
    val list = host.prefs.follow.mapNotNull { byId[it] }
    list.forEachIndexed { i, p -> c.add(line()); c.add(playerRow(host, p, i, star = false)) }
    if (list.isEmpty()) {
        c.add(line())
        val msg = if (host.prefs.follow.isNotEmpty() && byId.isEmpty()) "Cargando las plantillas…" else "Toca la estrella de cualquier jugador para seguirlo y verlo aquí."
        c.add(text(msg, 0.85f, color = Look.muted).pad(14, 12, 14, 14))
    }
    return c
}

/** Escudo del equipo (de la Euroliga o de football-data.org). Nada si no hay o con «Modo ahorro». */
fun Context.crest(host: Host, url: String?, sizeDp: Int): View? {
    if (url == null || host.prefs.on("saver")) return null
    return ImageView(this).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        Images.load(this, url, dp(sizeDp * 2), alpha = true)
    }
}

/** «[escudo] Baskonia   86»: una línea por equipo, como un marcador. */
fun Context.teamLine(host: Host, name: String, crestUrl: String?, score: Int?, em: Float = 1f, mono: Boolean = false, crestDp: Int = 28): View = hbox(10).apply {
    crest(host, crestUrl, crestDp)?.let { add(it, dp(crestDp), dp(crestDp)) }
    add(text(name, em, Weight.BOLD, mono = mono, lines = 1), 0, WRAP, 1f)
    if (score != null) add(text(score.toString(), em * 1.1f, Weight.BOLD, mono = true), WRAP, WRAP)
}

/** Tarjeta de calendario: los 2 últimos resultados y los próximos, con escudos y cuenta atrás. */
fun Context.fixturesCard(host: Host, team: String, titleText: String, max: Int): View {
    val c = card()
    c.add(cardHeader(titleText))
    val now = System.currentTimeMillis()
    val all = host.repo.fixtures().data.filter { it.team == team }
    val list = (all.filter { it.homeScore != null && it.time < now }.takeLast(2) + all.filter { it.time >= now - 3 * 3_600_000L && it.homeScore == null }).take(max)
    list.forEachIndexed { i, f ->
        c.add(line())
        val row = vbox(6).pad(16, 12)
        val played = f.homeScore != null && f.awayScore != null
        row.add(teamLine(host, f.home, f.homeCrest, if (played) f.homeScore else null))
        row.add(teamLine(host, f.away, f.awayCrest, if (played) f.awayScore else null))
        val tv = if (f.freeTv == true) ". En abierto" else ""
        val whenText = if (played) "Resultado, " + Fmt.ago(f.time) else Fmt.matchTime(f.time) + tv
        row.add(text(f.comp + ". " + whenText, 0.8f, color = Look.muted))
        if (!played && f.time > now) row.add(Countdown(this, f.time))
        row.contentDescription = (if (played) "${f.home} ${f.homeScore}, ${f.away} ${f.awayScore}" else "${f.home} contra ${f.away}") + ". ${f.comp}. $whenText"
        row.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        Enter.row(row, i)
        c.add(row)
    }
    if (list.isEmpty()) {
        c.add(line())
        val msg = if (host.repo.fixtures().updated <= 0) "Cargando el calendario…" else "No hay partidos en el calendario."
        c.add(text(msg, 0.85f, color = Look.muted).pad(16, 12))
    }
    return c
}

fun Context.emptyNote(s: String): TextView = text(s, 1f, color = Look.muted).pad(4, 24)

/** «Actualizado a las HH:MM» (y si no hay red, se dice). */
fun updatedNote(host: Host, updated: Long): String = when {
    updated <= 0 -> if (host.repo.offline) "Sin conexión." else "Cargando…"
    host.repo.offline -> "Sin conexión. Actualizado a las " + Fmt.hm(updated) + "."
    else -> "Actualizado a las " + Fmt.hm(updated) + "."
}

