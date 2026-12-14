package com.imanol.studio.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.imanol.studio.core.Config
import com.imanol.studio.core.Fmt
import com.imanol.studio.core.HttpError
import com.imanol.studio.core.Net
import com.imanol.studio.core.Prefs
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * De dónde salen los datos. Todo se lee al instante de la caché en disco y, si está viejo,
 * se pide en segundo plano; al llegar, onChange vuelve a pintar la pantalla.
 * Sin red, la app sigue funcionando con lo último que tenga y enseña su hora.
 */
interface Repo {
    var onChange: (() -> Unit)?
    val offline: Boolean
    /** El servidor de Cloudflare no responde (bloqueos de LaLiga): se usa la copia de GitHub Pages. */
    val workerBlocked: Boolean
    fun news(): Timed<List<NewsItem>>
    fun quotes(): Timed<List<Quote>>
    fun quote(id: String): Quote?
    fun series(id: String, per: String): DoubleArray?
    /** Lo mismo que series, con apertura, máximo, mínimo y fecha (gráfica de velas). */
    fun candles(id: String, per: String): Candles?
    /** Logotipo del valor (null si no tiene). */
    fun logo(id: String): String?
    /** Gráfica del día de un valor fijado, de la copia de GitHub Pages (no gasta consultas). */
    fun daySeries(id: String): DoubleArray?
    fun teams(): List<Team>
    fun season(playerId: String): Season?
    fun seasonMissing(playerId: String): Boolean
    fun live(): Timed<List<LiveGame>>
    fun fixtures(): Timed<List<Fixture>>
    fun videos(channels: List<Channel>): Timed<List<Video>>
    /** null mientras se busca. */
    fun searchChannels(q: String): List<Channel>?
    fun searchSymbols(q: String): List<SymbolHit>?
    /** La última búsqueda de canales falló (para no quedarse en «Buscando…»). */
    fun channelSearchFailed(q: String): Boolean
    /** Pide de nuevo lo que haya caducado. */
    fun refresh()
}

class NetRepo(ctx: Context, private val prefs: Prefs) : Repo {
    override var onChange: (() -> Unit)? = null
    override var offline = false; private set

    private val main = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(4)
    /** Estado de cada servidor: si uno no responde, durante 5 min se salta (sin esperar cada vez). */
    private val okUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val downUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val probeLock = Any()
    private val probePool = Executors.newSingleThreadExecutor()

    override val workerBlocked: Boolean get() = Config.API_URLS.all { System.currentTimeMillis() < (downUntil[it] ?: 0L) }

    /** Una sola comprobación rápida por servidor (3 s como mucho), compartida por todas las peticiones. */
    private fun up(base: String): Boolean {
        synchronized(probeLock) {
            val now = System.currentTimeMillis()
            if (now < (okUntil[base] ?: 0L)) return true
            if (now < (downUntil[base] ?: 0L)) return false
            val f = probePool.submit<String> { Net.get("$base/health", 3_000) }
            val ok = runCatching { f.get(3, java.util.concurrent.TimeUnit.SECONDS) }.isSuccess
            if (!ok) f.cancel(true)
            if (ok) okUntil[base] = now + 5 * 60_000L else downUntil[base] = now + 5 * 60_000L
            return ok
        }
    }

    /** Pide path al primer servidor que responda bien (si uno da error, se prueba el siguiente). */
    private fun fromServers(path: String): String {
        var last: IOException? = null
        for (base in Config.API_URLS) {
            if (!up(base)) continue
            try {
                // Las noticias se generan en el servidor: la primera vez pueden tardar más.
                return Net.get(base + path, if (path.startsWith("/news")) 20_000 else 6_000)
            } catch (h: HttpError) {
                if (h.code == 404) throw h
                last = h
            } catch (io: IOException) {
                downUntil[base] = System.currentTimeMillis() + 5 * 60_000L; okUntil.remove(base); last = io
            }
        }
        throw last ?: IOException("Ningún servidor responde")
    }

    private val dir = File(ctx.filesDir, "datos").apply { mkdirs() }
    private val inflight = HashSet<String>()
    private val failed = HashSet<String>()
    private val mem = HashMap<String, Entry>()
    private val parsed = HashMap<String, Pair<Entry, Any?>>()

    private class Entry(val text: String, val at: Long)

    private fun entry(key: String): Entry? = mem[key] ?: File(dir, key).takeIf { it.exists() }?.let {
        Entry(it.readText(), it.lastModified()).also { e -> mem[key] = e }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> read(key: String, parse: (String) -> T): T? {
        val e = entry(key) ?: return null
        parsed[key]?.let { (pe, v) -> if (pe === e) return v as T }
        val v = runCatching { parse(e.text) }.getOrNull()
        parsed[key] = e to v
        return v
    }

    /**
     * Pide url si lo guardado en key tiene más de ttlMs. Un 404 se guarda como «sin datos».
     * Si el servidor no responde (red cortada o Cloudflare bloqueado), prueba con fallback:
     * la copia de GitHub Pages o, para el marcador, la Euroliga directamente.
     */
    private fun ensure(key: String, url: String, ttlMs: Long, fallback: (() -> String)? = null) {
        val e = entry(key)
        if (e != null && System.currentTimeMillis() - e.at < ttlMs) return
        if (!inflight.add(key)) return
        pool.execute {
            val result = runCatching {
                try {
                    if (url.startsWith(API)) fromServers(url.removePrefix(API)) else Net.get(url)
                } catch (h: HttpError) {
                    if (h.code == 404) MISSING else if (fallback != null) fallback() else throw h
                } catch (io: IOException) {
                    fallback?.invoke() ?: throw io
                }
            }
            main.post {
                inflight.remove(key)
                if (result.isFailure) failed += key else failed -= key
                result.onSuccess { text ->
                    File(dir, key).writeText(text)
                    mem[key] = Entry(text, System.currentTimeMillis())
                    offline = false
                    onChange?.invoke()
                }.onFailure { err ->
                    val wasOffline = offline
                    offline = err is IOException && err !is HttpError
                    if (wasOffline != offline || key.startsWith("yt-")) onChange?.invoke()
                }
            }
        }
    }

    private val API = "api:"
    private fun api(path: String) = API + path
    private fun copy(name: String): () -> String = { Net.get(Config.PAGES_URL + "/api/" + name) }
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun safe(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), "_").take(60)
    private fun sig(list: List<String>) = Integer.toHexString(list.joinToString(",").hashCode())

    private val min = 60_000L
    private val MISSING = "{" + "\"missing\":true" + "}"
    private fun <T> none() = Timed<List<T>>(emptyList(), 0, false)

    override fun news(): Timed<List<NewsItem>> {
        // Del servidor (siempre al día); si no responde ninguno, la copia de GitHub Pages.
        ensure("news.json", api("/news"), prefs.refreshMinutes * min) { Net.get(Config.NEWS_URL) }
        return read("news.json", Parsers::news) ?: none()
    }

    override fun quotes(): Timed<List<Quote>> {
        val pins = prefs.pins
        if (pins.isEmpty()) return none()
        val key = "quotes-" + sig(pins)
        ensure(key, api("/quotes?symbols=" + enc(pins.joinToString(","))), 5 * min, copy("quotes.json"))
        val t = read(key, Parsers::quotes) ?: return none()
        val byId = t.data.associateBy { it.id }
        return t.copy(data = pins.mapNotNull { byId[it] })
    }

    override fun quote(id: String): Quote? {
        quotes().data.firstOrNull { it.id == id }?.let { return it }
        val key = "quote-" + safe(id)
        ensure(key, api("/quotes?symbols=" + enc(id)), 5 * min, copy("quotes.json"))
        return read(key, Parsers::quotes)?.data?.firstOrNull { it.id == id }
    }

    override fun series(id: String, per: String): DoubleArray? {
        val key = "series-" + safe(id) + "-" + per
        val ttl = when (per) { "1D" -> 10 * min; "1S" -> 60 * min; else -> 12 * 60 * min }
        ensure(key, api("/series?symbol=" + enc(id) + "&per=" + per), ttl) {
            val root = org.json.JSONObject(Net.get(Config.PAGES_URL + "/api/series.json"))
            val values = root.optJSONObject("series")?.optJSONObject(id)?.optJSONArray(per) ?: throw IOException("sin copia de $id")
            org.json.JSONObject().put("values", values).put("candles", root.optJSONObject("candles")?.optJSONObject(id)?.optJSONArray(per) ?: org.json.JSONArray()).toString()
        }
        return read(key, Parsers::series)
    }

    override fun candles(id: String, per: String): Candles? {
        series(id, per)
        return entry("series-" + safe(id) + "-" + per)?.let { runCatching { Parsers.candles(it.text) }.getOrNull() }
    }

    override fun logo(id: String): String? {
        if (id.contains("/")) return null
        ensure("logos.json", Config.PAGES_URL + "/api/logos.json", 7 * 24 * 60 * min)
        read("logos.json") { org.json.JSONObject(it).optJSONObject("logos") }?.let { m ->
            if (m.has(id)) return m.optString(id).ifEmpty { null }.takeIf { !m.isNull(id) }
        }
        val key = "logo-" + safe(id)
        ensure(key, api("/logo?symbol=" + enc(id)), 30 * 24 * 60 * min)
        return read(key) { org.json.JSONObject(it).optString("url").ifEmpty { null }.takeIf { u -> u != "null" } }
    }

    override fun daySeries(id: String): DoubleArray? {
        ensure("series-copy.json", Config.PAGES_URL + "/api/series.json", 30 * min)
        return read("series-copy.json") { org.json.JSONObject(it).optJSONObject("series") }?.optJSONObject(id)?.optJSONArray("1D")?.let { arr ->
            DoubleArray(arr.length()) { arr.optDouble(it) }.filter { !it.isNaN() }.toDoubleArray()
        }
    }

    override fun teams(): List<Team> {
        val out = ArrayList<Team>()
        for (t in listOf("baskonia", "alaves")) {
            ensure("players-$t", api("/players?team=$t"), 24 * 60 * min, copy("players-$t.json"))
            read("players-$t", Parsers::teams)?.let(out::addAll)
        }
        return out
    }

    override fun season(playerId: String): Season? {
        if (playerId.startsWith("al-")) return null
        val key = "player-" + safe(playerId)
        ensure(key, api("/player?id=" + enc(playerId) + "&comp=euro"), 6 * 60 * min) {
            org.json.JSONObject(Net.get(Config.PAGES_URL + "/api/seasons.json")).optJSONObject("players")?.optJSONObject(playerId)?.toString() ?: MISSING
        }
        return read(key) { if (Parsers.isMissing(it)) null else Parsers.season(org.json.JSONObject(it)) }
    }

    override fun seasonMissing(playerId: String): Boolean =
        playerId.startsWith("al-") || entry("player-" + safe(playerId))?.let { Parsers.isMissing(it.text) } == true

    override fun live(): Timed<List<LiveGame>> {
        // Cada 30 s si hay partido cerca; si no, cada 10 min.
        val soon = fixtures().data.any { kotlin.math.abs(it.time - System.currentTimeMillis()) < 3 * 60 * min }
        val fx = fixtures().data
        ensure("live.json", api("/live"), if (soon) 30_000L else 10 * min) { liveFallback(fx) }
        return read("live.json", Parsers::live) ?: none()
    }

    override fun fixtures(): Timed<List<Fixture>> {
        ensure("fixtures.json", api("/fixtures"), 60 * min, copy("fixtures.json"))
        return read("fixtures.json", Parsers::fixtures) ?: none()
    }

    override fun videos(channels: List<Channel>): Timed<List<Video>> {
        val ids = channels.map { it.id }.filter { it.startsWith("UC") }
        if (ids.isEmpty()) return none()
        val key = "videos-" + sig(ids)
        ensure(key, api("/yt/videos?channels=" + enc(ids.joinToString(","))), 30 * min, copy("videos.json"))
        return read(key, Parsers::videos) ?: none()
    }

    override fun channelSearchFailed(q: String): Boolean = ("yt-" + safe(q.trim())) in failed

    override fun searchChannels(q: String): List<Channel>? {
        val t = q.trim()
        if (t.length < 2) return emptyList()
        val key = "yt-" + safe(t)
        ensure(key, api("/yt/search?q=" + enc(t)), 24 * 60 * min)
        return read(key, Parsers::channels)
    }

    // Buscador de valores: lista de empresas y fondos de EE. UU. (GitHub Pages, una vez a la semana).
    // Se busca dentro del móvil: no gasta consultas y funciona sin el servidor.
    @Volatile private var catalog: List<SymbolHit>? = null
    private var catalogLoading = false

    override fun searchSymbols(q: String): List<SymbolHit>? {
        val t = Fmt.norm(q.trim())
        if (t.length < 2) return emptyList()
        ensure("catalog.json", Config.PAGES_URL + "/api/catalog.json", 7 * 24 * 60 * min)
        val list = catalog
        if (list == null) {
            val e = entry("catalog.json") ?: return null
            if (!catalogLoading) {
                catalogLoading = true
                pool.execute {
                    val parsed = runCatching { Parsers.catalog(e.text) }.getOrNull()
                    main.post { catalog = parsed; catalogLoading = false; onChange?.invoke() }
                }
            }
            return null
        }
        val up = q.trim().uppercase()
        val exact = list.filter { it.id == up }
        val starts = list.filter { it.id != up && it.id.startsWith(up) }.take(5)
        val named = list.filter { it.id != up && Fmt.norm(it.name).contains(t) }.sortedBy { it.name.length }.take(20)
        return (exact + named + starts).distinctBy { it.id }.take(25)
    }

    /** Copia de GitHub Pages y, si el Baskonia juega ahora, su marcador directo de la Euroliga. */
    private fun liveFallback(fx: List<Fixture>): String {
        val snap = runCatching { org.json.JSONObject(Net.get(Config.PAGES_URL + "/api/live.json")) }.getOrNull()
            ?: org.json.JSONObject().put("games", org.json.JSONArray())
        val now = System.currentTimeMillis()
        val g = fx.firstOrNull { it.team == "baskonia" && it.code != null && now > it.time - 30 * min && now < it.time + 180 * min } ?: return snap.toString()
        val direct = runCatching { EuroDirect.game(g) }.getOrNull() ?: return snap.toString()
        val games = org.json.JSONArray().put(direct)
        val old = snap.optJSONArray("games") ?: org.json.JSONArray()
        for (i in 0 until old.length()) old.optJSONObject(i)?.let { if (it.optString("team") != "baskonia") games.put(it) }
        return snap.put("games", games).put("updated", java.time.Instant.now().toString()).toString()
    }

    override fun refresh() {
        news(); quotes(); fixtures(); live(); teams()
        videos(prefs.channels)
    }
}

/** Filtros que dependen de los Ajustes: fuentes activadas, equipos y política española. */
object NewsFilter {
    /** Interruptores de las fuentes de baloncesto y del Alavés. */
    private val SOURCE_KEYS = mapOf("piratas" to "sP", "elcorreo" to "sCorreo")

    fun apply(items: List<NewsItem>, prefs: Prefs): List<NewsItem> {
        val econ = prefs.econSources.toSet()
        return items.filter { n -> keep(n, prefs, econ) }
    }

    private fun keep(n: NewsItem, prefs: Prefs, econ: Set<String>): Boolean {
        val key = SOURCE_KEYS[n.sourceId]
        // Economía: solo las fuentes elegidas. Las de otro idioma, solo si ya vienen traducidas.
        if (n.section == "econ" && n.sourceId !in econ) return false
        if (n.lang != "es" && n.original == null) return false
        return (key == null || prefs.on(key)) && !(n.politics && prefs.on("noPol")) &&
            !(n.team == "baskonia" && !prefs.on("favB")) && !(n.team == "alaves" && !prefs.on("favA"))
    }

    /** Catálogo de fuentes de economía (las mismas que lee el servidor). */
    class Source(val id: String, val name: String, val country: String, val lang: String)

    val ECON_SOURCES = listOf(
        Source("expansion", "Expansión", "España", "es"),
        Source("cincodias", "Cinco Días", "España", "es"),
        Source("elpais", "El País Economía", "España", "es"),
        Source("bloomberg", "Bloomberg", "Estados Unidos", "en"),
        Source("ft", "Financial Times", "Reino Unido", "en"),
        Source("economist", "The Economist", "Reino Unido", "en"),
        Source("wsj", "The Wall Street Journal", "Estados Unidos", "en"),
        Source("nikkei", "Nikkei Asia", "Japón", "en"),
        Source("handelsblatt", "Handelsblatt", "Alemania", "de"),
        Source("lemonde", "Le Monde Économie", "Francia", "fr"),
    )

    val LANG_NAME = mapOf("es" to "español", "en" to "inglés", "de" to "alemán", "fr" to "francés")
}
