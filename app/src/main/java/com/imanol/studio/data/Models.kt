package com.imanol.studio.data

/** Una noticia: solo titular, fuente, hora y enlace. Nunca el texto completo. */
data class NewsItem(
    val id: String,
    val title: String,
    val source: String,
    val sourceId: String,
    val time: Long,
    val link: String,
    val tag: String,
    val section: String,
    val team: String?,
    val image: String?,
    val politics: Boolean,
    /** Idioma original de la fuente (es, en, de, fr). */
    val lang: String = "es",
    /** Titular original si se ha traducido al español. */
    val original: String? = null,
)

data class Video(
    val id: String,
    val channelId: String,
    val channel: String,
    val title: String,
    val time: Long,
    val thumb: String?,
    val sample: Boolean = false,
    /** Short de YouTube (vertical). */
    val short: Boolean = false,
)

data class Channel(val id: String, val name: String, val sub: String)

data class Quote(
    val id: String,
    val symbol: String,
    val name: String,
    val full: String,
    /** idx = índice, es = España, us = EE. UU., mat = oro, petróleo y divisas. */
    val kind: String,
    val price: Double,
    val prevClose: Double,
    val open: Double?,
    val dayHigh: Double?,
    val dayLow: Double?,
    val yearHigh: Double?,
    val yearLow: Double?,
    val decimals: Int,
    val currency: String,
    val about: String,
    val series: Map<String, DoubleArray>,
) {
    val change: Double get() = price - prevClose
    val pct: Double get() = if (prevClose == 0.0) 0.0 else (price / prevClose - 1.0) * 100.0
}

data class Player(val id: String, val name: String, val team: String, val pos: String, val photo: String?)

/** Velas de una gráfica: fecha, apertura, máximo, mínimo y cierre de cada punto. */
class Candles(val t: Array<String>, val o: DoubleArray, val h: DoubleArray, val l: DoubleArray, val c: DoubleArray) {
    val size get() = c.size
}

/** Resultado del buscador de valores (sin precio todavía). */
data class SymbolHit(val id: String, val name: String, val full: String, val kind: String)

/** Línea de un jugador nuestro en el partido en directo (para el aviso de «Mis jugadores»). */
data class LiveLine(val id: String, val name: String, val pts: Int, val reb: Int, val ast: Int, val min: Int, val value: Int, val side: String = "")

data class Team(val team: String, val sport: String, val club: String, val players: List<Player>)

/** Línea de un partido del jugador. Solo trae las claves que dé la fuente. */
data class GameLog(
    val rival: String,
    val home: Boolean,
    val us: Int?,
    val them: Int?,
    val date: String,
    val line: Map<String, Double>,
)

/**
 * Temporada de un jugador en una competición. Los campos que la fuente no da
 * se quedan en null y la ficha los oculta (nunca se ponen ceros falsos).
 */
data class Season(
    val sport: String,
    val comp: String,
    val values: Map<String, Double>,
    val last: List<GameLog>,
) {
    operator fun get(key: String): Double? = values[key]
}

data class TeamScore(val name: String, val short: String, val score: Int?, val crest: String? = null)

data class TeamStat(val label: String, val home: String, val away: String)

data class Play(val t: String, val text: String)

data class LiveGame(
    val id: String,
    val team: String,
    val sport: String,
    val comp: String,
    val round: String,
    /** live, final o scheduled. */
    val status: String,
    val clock: String,
    val period: Int,
    val periodLabel: String,
    val home: TeamScore,
    val away: TeamScore,
    val periods: List<Pair<Int?, Int?>>,
    val stats: List<TeamStat>,
    val plays: List<Play>,
    val players: List<LiveLine> = emptyList(),
)

data class Fixture(
    val team: String,
    val comp: String,
    val home: String,
    val away: String,
    val time: Long,
    val freeTv: Boolean?,
    val homeScore: Int? = null,
    val awayScore: Int? = null,
    /** Código del partido en la Euroliga (para leer el marcador directamente). */
    val code: Int? = null,
    val homeCrest: String? = null,
    val awayCrest: String? = null,
)

/** Un dato con la hora a la que se obtuvo, para enseñar «actualizado a las HH:MM». */
data class Timed<T>(val data: T, val updated: Long, val sample: Boolean)
