package com.imanol.studio.core

import android.content.Context
import com.imanol.studio.data.Channel
import com.imanol.studio.data.NewsItem
import com.imanol.studio.data.Video
import org.json.JSONArray
import org.json.JSONObject

/** Ajustes, fijados, seguidos, canales y guardados. Todo se guarda solo, al momento. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("studio", Context.MODE_PRIVATE)

    companion object {
        /** Interruptores y su valor de fábrica (sección 6 del encargo). */
        val DEFAULTS = mapOf(
            "favB" to true, "favA" to true,
            "aStart" to true, "aFinal" to true, "aQuarter" to false, "aBreaking" to false, "aMarket" to false, "aPlayer" to true,
            "hLive" to true, "hPlayers" to true, "ticker" to true, "hMarkets" to true, "hTiles" to true, "hLatest" to true, "hQuote" to true,
            "sP" to true, "sCorreo" to true, "noPol" to true,
            "navNames" to false,
            "anim" to true, "glass" to true, "saver" to false, "wifi" to true,
        )

        /**
         * Valores que vienen fijados. El plan gratis de Twelve Data solo da EE. UU. y divisas
         * (decidido con Imanol el 13-12-2026): los índices van a través de sus fondos (SPY, QQQ, DIA).
         */
        val DEFAULT_PINS = listOf("SPY", "QQQ", "DIA", "EUR/USD", "AAPL", "MSFT", "NVDA", "AMZN", "GOOGL", "TSLA")
        /** Damion Baugh (código de la Euroliga 014736) y Lucas Boyé. */
        val DEFAULT_FOLLOW = listOf("bk-014736", "al-lucas-boye")

        /** Canales que vienen puestos (ids comprobados el 13-12-2026 con su RSS). */
        val DEFAULT_CHANNELS = listOf(
            Channel("UCXlVmSc-fSgs7EgjRZWtr7w", "Sergio Basket", "Vlogs y análisis de baloncesto"),
            Channel("UCrkn0dyOSygXOzTwiOKBs8Q", "Baskonia", "Canal oficial del club"),
            Channel("UCjZh7FzztNo3up7mD75DAiQ", "Liga Endesa", "Resúmenes y mejores jugadas de la ACB"),
            Channel("UCGr3nR_XH9r6E5b09ZJAT9w", "EuroLeague", "Canal oficial de la Euroliga"),
            Channel("UCWJ2lWNubArHWmf3FIHbfcQ", "NBA", "Canal oficial de la NBA"),
        )
    }

    fun on(key: String): Boolean = sp.getBoolean(key, DEFAULTS[key] ?: false)
    fun set(key: String, v: Boolean) = sp.edit().putBoolean(key, v).apply()

    /** 0 = Grande (20 sp), 1 = Muy grande (23 sp), 2 = Enorme (26 sp). */
    var size: Int
        get() = sp.getInt("size", 0).coerceIn(0, 2)
        set(v) = sp.edit().putInt("size", v).apply()

    var dark: Boolean
        get() = sp.getBoolean("dark", true)
        set(v) = sp.edit().putBoolean("dark", v).apply()

    /** Cambio de la bolsa en puntos en vez de en %. */
    var changeInPoints: Boolean
        get() = sp.getBoolean("chgPts", false)
        set(v) = sp.edit().putBoolean("chgPts", v).apply()

    /** Minutos entre actualizaciones de noticias: 15, 30 o 60. */
    var refreshMinutes: Int
        get() = sp.getInt("refresh", 15)
        set(v) = sp.edit().putInt("refresh", v).apply()

    var readerScale: Float
        get() = sp.getFloat("readerScale", 1f)
        set(v) = sp.edit().putFloat("readerScale", v).apply()

    // ---------- Listas ----------
    private fun strings(key: String, def: List<String>): List<String> {
        val raw = sp.getString(key, null) ?: return def
        return runCatching { JSONArray(raw).let { a -> List(a.length()) { a.getString(it) } } }.getOrDefault(def)
    }

    private fun putStrings(key: String, v: List<String>) = sp.edit().putString(key, JSONArray(v).toString()).apply()

    var pins: List<String>
        // Los fijados de la versión de prueba (índices europeos) ya no existen en la gratuita: se quitan.
        get() = strings("pins", DEFAULT_PINS).filter { it.isNotEmpty() && it == it.uppercase() }
        set(v) = putStrings("pins", v.distinct())

    /** Fuentes de economía elegidas (por defecto, Expansión y Cinco Días). */
    var econSources: List<String>
        get() = strings("econSources", listOf("expansion", "cincodias"))
        set(v) = putStrings("econSources", v.distinct())

    var follow: List<String>
        get() = strings("follow", DEFAULT_FOLLOW).map { if (it == "bk-damion-baugh") "bk-014736" else it }
        set(v) = putStrings("follow", v.distinct())

    var channels: List<Channel>
        get() {
            val raw = sp.getString("chans", null) ?: return DEFAULT_CHANNELS
            return runCatching {
                val a = JSONArray(raw)
                // El primer canal del Baskonia que venía puesto no era el oficial: se cambia solo.
                List(a.length()) { a.getJSONObject(it).let { o -> Channel(o.getString("id").replace("UCp-TRpwgCqVCvAnZp1D_YXg", "UCrkn0dyOSygXOzTwiOKBs8Q"), o.getString("name"), o.optString("sub")) } }
            }.getOrDefault(DEFAULT_CHANNELS)
        }
        set(v) {
            val a = JSONArray()
            v.distinctBy { it.id }.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("sub", it.sub)) }
            sp.edit().putString("chans", a.toString()).apply()
        }

    // ---------- Guardados (noticias y vídeos) ----------
    sealed class Saved(val id: String, val savedAt: Long) {
        class News(val item: NewsItem, at: Long) : Saved(item.id, at)
        class Clip(val video: Video, at: Long) : Saved(video.id, at)
    }

    private fun savedJson(): JSONObject = runCatching { JSONObject(sp.getString("saved", "{}")!!) }.getOrDefault(JSONObject())

    fun isSaved(id: String): Boolean = savedJson().has(id)

    fun saved(): List<Saved> {
        val o = savedJson()
        val out = ArrayList<Saved>()
        for (k in o.keys()) {
            val s = o.optJSONObject(k) ?: continue
            val at = s.optLong("at")
            runCatching {
                if (s.optString("type") == "video") out += Saved.Clip(
                    Video(k, s.getString("channelId"), s.getString("channel"), s.getString("title"), s.optLong("time"), s.optString("thumb").ifEmpty { null }, s.optBoolean("sample"), s.optBoolean("short")), at)
                else out += Saved.News(
                    NewsItem(k, s.getString("title"), s.optString("source"), s.optString("sourceId"), s.optLong("time"), s.getString("link"),
                        s.optString("tag"), s.optString("section"), s.optString("team").ifEmpty { null }, s.optString("image").ifEmpty { null }, false), at)
            }
        }
        return out.sortedByDescending { it.savedAt }
    }

    /** Guarda o quita. Devuelve true si ha quedado guardado. */
    fun toggleSaved(news: NewsItem): Boolean = toggle(news.id) {
        JSONObject().put("type", "news").put("title", news.title).put("source", news.source).put("sourceId", news.sourceId)
            .put("time", news.time).put("link", news.link).put("tag", news.tag).put("section", news.section)
            .put("team", news.team ?: "").put("image", news.image ?: "")
    }

    fun toggleSaved(v: Video): Boolean = toggle(v.id) {
        JSONObject().put("type", "video").put("channelId", v.channelId).put("channel", v.channel).put("title", v.title)
            .put("time", v.time).put("thumb", v.thumb ?: "").put("sample", v.sample).put("short", v.short)
    }

    private fun toggle(id: String, make: () -> JSONObject): Boolean {
        val o = savedJson()
        val nowSaved = if (o.has(id)) { o.remove(id); false } else { o.put(id, make().put("at", System.currentTimeMillis())); true }
        sp.edit().putString("saved", o.toString()).apply()
        return nowSaved
    }
}
