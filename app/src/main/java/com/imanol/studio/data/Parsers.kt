package com.imanol.studio.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime

/**
 * Lectores del JSON que da el servidor (y de los datos de ejemplo, que usan el mismo formato).
 * Son tolerantes: un elemento roto se salta y no tumba la lista entera.
 */
object Parsers {

    fun time(s: String?): Long =
        if (s.isNullOrBlank()) 0L
        else runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrDefault(0L)

    private fun JSONObject.str(k: String): String? = if (isNull(k)) null else optString(k).takeIf { it.isNotEmpty() }
    private fun JSONObject.dbl(k: String): Double? = if (!has(k) || isNull(k)) null else optDouble(k).takeIf { !it.isNaN() }
    private fun JSONObject.int(k: String): Int? = dbl(k)?.toInt()
    private inline fun <T> JSONArray?.each(f: (JSONObject) -> T?): List<T> {
        if (this == null) return emptyList()
        val out = ArrayList<T>(length())
        for (i in 0 until length()) {
            val o = optJSONObject(i) ?: continue
            runCatching { f(o) }.getOrNull()?.let(out::add)
        }
        return out
    }

    // ---------- Noticias ----------
    fun news(json: String): Timed<List<NewsItem>> {
        val root = JSONObject(json)
        val items = root.optJSONArray("items").each { o ->
            val title = o.str("title") ?: return@each null
            val link = o.str("link") ?: return@each null
            NewsItem(
                id = o.str("id") ?: link,
                title = title.trim(),
                source = o.str("source") ?: "",
                sourceId = o.str("sourceId") ?: "",
                time = time(o.str("time")),
                link = link,
                tag = o.str("tag") ?: "",
                section = o.str("section") ?: "basket",
                team = o.str("team"),
                image = o.str("image"),
                politics = o.optBoolean("pol", false),
                lang = o.str("lang") ?: "es",
                original = if (o.optBoolean("translated", false)) o.str("orig") else null,
            )
        }.sortedByDescending { it.time }
        return Timed(items, time(root.str("generated")), root.optBoolean("sample", false))
    }

    // ---------- Bolsa ----------
    fun quotes(json: String): Timed<List<Quote>> {
        val root = JSONObject(json)
        val list = root.optJSONArray("quotes").each { o ->
            val price = o.dbl("price") ?: return@each null
            val prev = o.dbl("prevClose") ?: return@each null
            val series = HashMap<String, DoubleArray>()
            o.optJSONObject("series")?.let { s ->
                for (k in s.keys()) {
                    val a = s.optJSONArray(k) ?: continue
                    series[k] = DoubleArray(a.length()) { a.optDouble(it) }.filter { !it.isNaN() }.toDoubleArray()
                }
            }
            Quote(
                id = o.str("id") ?: o.str("symbol") ?: return@each null,
                symbol = o.str("symbol") ?: "",
                name = o.str("name") ?: o.str("symbol") ?: "",
                full = o.str("full") ?: o.str("name") ?: "",
                kind = o.str("kind") ?: "idx",
                price = price,
                prevClose = prev,
                open = o.dbl("open"),
                dayHigh = o.dbl("dayHigh"),
                dayLow = o.dbl("dayLow"),
                yearHigh = o.dbl("yearHigh"),
                yearLow = o.dbl("yearLow"),
                decimals = o.int("decimals") ?: 2,
                currency = o.str("currency") ?: "",
                about = o.str("about") ?: "",
                series = series,
            )
        }
        return Timed(list, time(root.str("updated")), root.optBoolean("sample", false))
    }

    // ---------- Plantillas ----------
    fun teams(json: String): List<Team> = JSONObject(json).optJSONArray("teams").each { t ->
        val team = t.str("team") ?: return@each null
        Team(
            team = team,
            sport = t.str("sport") ?: "basket",
            club = t.str("club") ?: team,
            players = t.optJSONArray("players").each { p ->
                Player(p.str("id") ?: return@each null, p.str("name") ?: return@each null, team, p.str("pos") ?: "", p.str("photo"))
            },
        )
    }

    // ---------- Temporada de un jugador ----------
    private val SEASON_SKIP = setOf("sport", "comp", "last")

    fun season(o: JSONObject): Season {
        val values = HashMap<String, Double>()
        for (k in o.keys()) if (k !in SEASON_SKIP) o.dbl(k)?.let { values[k] = it }
        val last = o.optJSONArray("last").each { g ->
            val line = HashMap<String, Double>()
            g.optJSONObject("line")?.let { l -> for (k in l.keys()) l.dbl(k)?.let { line[k] = it } }
            GameLog(g.str("rival") ?: return@each null, g.optBoolean("home", true), g.int("us"), g.int("them"), g.str("date") ?: "", line)
        }
        return Season(o.str("sport") ?: "basket", o.str("comp") ?: "", values, last)
    }

    /** Fichero con todas las temporadas: { "idJugador": { "acb": {...}, "euro": {...} } }. */
    fun seasons(json: String): Map<String, Map<String, Season>> {
        val root = JSONObject(json)
        val out = HashMap<String, Map<String, Season>>()
        for (pid in root.keys()) {
            val comps = root.optJSONObject(pid) ?: continue
            val m = HashMap<String, Season>()
            for (c in comps.keys()) comps.optJSONObject(c)?.let { runCatching { m[c] = season(it) } }
            out[pid] = m
        }
        return out
    }

    // ---------- Marcador en directo ----------
    fun live(json: String): Timed<List<LiveGame>> {
        val root = JSONObject(json)
        val games = root.optJSONArray("games").each { g ->
            fun team(k: String): TeamScore {
                val t = g.getJSONObject(k)
                val name = t.str("name") ?: "?"
                return TeamScore(name, t.str("short") ?: name, t.int("score"), t.str("crest"))
            }
            val periods = ArrayList<Pair<Int?, Int?>>()
            g.optJSONArray("periods")?.let { a ->
                for (i in 0 until a.length()) {
                    val p = a.optJSONArray(i) ?: continue
                    periods += Pair(p.opt(0).asInt(), p.opt(1).asInt())
                }
            }
            LiveGame(
                id = g.str("id") ?: return@each null,
                team = g.str("team") ?: "",
                sport = g.str("sport") ?: "basket",
                comp = g.str("comp") ?: "",
                round = g.str("round") ?: "",
                status = g.str("status") ?: "scheduled",
                clock = g.str("clock") ?: "",
                period = g.int("period") ?: 0,
                periodLabel = g.str("periodLabel") ?: "",
                home = team("home"),
                away = team("away"),
                periods = periods,
                stats = g.optJSONArray("stats").each { s -> TeamStat(s.str("label") ?: return@each null, s.optString("home", "–"), s.optString("away", "–")) },
                plays = g.optJSONArray("plays").each { p -> Play(p.optString("t", ""), p.str("text") ?: return@each null) },
                players = g.optJSONArray("players").each { p ->
                    LiveLine(p.str("id") ?: return@each null, p.str("name") ?: "", p.int("pts") ?: 0, p.int("reb") ?: 0, p.int("ast") ?: 0, p.int("min") ?: 0, p.int("val") ?: 0, p.str("side") ?: "")
                },
            )
        }
        return Timed(games, time(root.str("updated")), root.optBoolean("sample", false))
    }

    private fun Any?.asInt(): Int? = (this as? Number)?.toInt()

    // ---------- Calendario ----------
    fun fixtures(json: String): Timed<List<Fixture>> {
        val root = JSONObject(json)
        val list = root.optJSONArray("fixtures").each { f ->
            Fixture(
                team = f.str("team") ?: return@each null,
                comp = f.str("comp") ?: "",
                home = f.str("home") ?: return@each null,
                away = f.str("away") ?: return@each null,
                time = time(f.str("time")),
                freeTv = if (f.has("freeTv") && !f.isNull("freeTv")) f.optBoolean("freeTv") else null,
                homeScore = f.int("homeScore"),
                awayScore = f.int("awayScore"),
                code = f.int("code"),
                homeCrest = f.str("homeCrest"),
                awayCrest = f.str("awayCrest"),
            )
        }.sortedBy { it.time }
        return Timed(list, time(root.str("updated")), root.optBoolean("sample", false))
    }

    // ---------- Vídeos, canales, buscador de valores y gráficas ----------
    fun videos(json: String): Timed<List<Video>> {
        val root = JSONObject(json)
        val list = root.optJSONArray("videos").each { v ->
            Video(v.str("id") ?: return@each null, v.str("channelId") ?: "", v.str("channel") ?: "", v.str("title") ?: return@each null, time(v.str("time")), v.str("thumb"),
                short = v.optBoolean("short", false))
        }.sortedByDescending { it.time }
        return Timed(list, time(root.str("updated")), false)
    }

    fun channels(json: String): List<Channel> = JSONObject(json).optJSONArray("channels").each { c ->
        Channel(c.str("id") ?: return@each null, c.str("name") ?: return@each null, c.str("sub") ?: "")
    }

    fun symbols(json: String): List<SymbolHit> = JSONObject(json).optJSONArray("results").each { r ->
        val id = r.str("id") ?: r.str("symbol") ?: return@each null
        SymbolHit(id, r.str("name") ?: id, r.str("full") ?: "", r.str("kind") ?: "us")
    }

    /** Velas si el servidor las da; si no (datos antiguos), velas planas con el cierre. */
    fun candles(json: String): Candles {
        val root = JSONObject(json)
        val arr = root.optJSONArray("candles")
        if (arr != null && arr.length() > 1) {
            val rows = (0 until arr.length()).mapNotNull { arr.optJSONArray(it) }.filter { it.length() >= 5 && !it.optDouble(4).isNaN() }
            return Candles(Array(rows.size) { rows[it].optString(0) },
                DoubleArray(rows.size) { rows[it].optDouble(1).takeIf { v -> !v.isNaN() } ?: rows[it].optDouble(4) },
                DoubleArray(rows.size) { rows[it].optDouble(2).takeIf { v -> !v.isNaN() } ?: rows[it].optDouble(4) },
                DoubleArray(rows.size) { rows[it].optDouble(3).takeIf { v -> !v.isNaN() } ?: rows[it].optDouble(4) },
                DoubleArray(rows.size) { rows[it].optDouble(4) })
        }
        val c = series(json)
        return Candles(Array(c.size) { "" }, c, c, c, c)
    }

    fun series(json: String): DoubleArray {
        val a = JSONObject(json).optJSONArray("values") ?: return DoubleArray(0)
        return DoubleArray(a.length()) { a.optDouble(it) }.filter { !it.isNaN() }.toDoubleArray()
    }

    /** Respuesta de «sin datos» del servidor. */
    fun isMissing(json: String): Boolean = runCatching { JSONObject(json).optBoolean("missing", false) }.getOrDefault(false)

    /** Lista de valores para el buscador: [símbolo, nombre] o [símbolo, nombre, "mat"] para divisas. */
    fun catalog(json: String): List<SymbolHit> {
        val a = JSONObject(json).optJSONArray("items") ?: return emptyList()
        val out = ArrayList<SymbolHit>(a.length())
        for (i in 0 until a.length()) {
            val r = a.optJSONArray(i) ?: continue
            val sym = r.optString(0); val name = r.optString(1)
            if (sym.isEmpty() || name.isEmpty()) continue
            val kind = r.optString(2, "us").ifEmpty { "us" }
            out += SymbolHit(sym, name, name + if (kind == "mat") " · Divisas" else " · EE. UU.", kind)
        }
        return out
    }
}
