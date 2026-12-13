package com.imanol.studio.data

import com.imanol.studio.core.Net
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Marcador del Baskonia leído directamente de la API pública de la Euroliga (sin clave).
 * Solo se usa si el Worker no responde (por ejemplo, durante los bloqueos de LaLiga a Cloudflare).
 * Devuelve el partido en el mismo formato que /live del servidor.
 */
object EuroDirect {
    private const val LIVE = "https://live.euroleague.net/api/"

    fun season(today: LocalDate = LocalDate.now()) = "E" + (if (today.monthValue >= 7) today.year else today.year - 1)

    private val PLAY = mapOf(
        "2FGM" to "Canasta de 2 de %", "2FGA" to "Fallo de 2 de %", "3FGM" to "Triple de %", "3FGA" to "Fallo en el triple de %",
        "FTM" to "Tiro libre anotado por %", "FTA" to "Tiro libre fallado por %", "D" to "Rebote defensivo de %", "O" to "Rebote ofensivo de %",
        "AS" to "Asistencia de %", "ST" to "Robo de %", "TO" to "Pérdida de %", "FV" to "Tapón de %", "CM" to "Falta de %",
        "TOUT" to "Tiempo muerto de %", "BP" to "Empieza el cuarto", "EP" to "Fin del cuarto", "EG" to "Final del partido",
    )

    /** «HOWARD, MARKUS» → «Markus Howard». */
    fun personName(raw: String?): String {
        val parts = (raw ?: "").split(',').map { it.trim() }
        val full = if (parts.size > 1 && parts[1].isNotEmpty()) parts[1] + " " + parts[0] else parts[0]
        val out = StringBuilder()
        var up = true
        for (c in full.lowercase()) {
            out.append(if (up) c.uppercaseChar() else c)
            up = c == ' ' || c == '-' || c == '.' || c == '\''
        }
        return out.toString()
    }

    private fun periodLabel(n: Int) = when {
        n > 4 -> "Prórroga"
        n == 1 || n == 3 -> "$n.er cuarto"
        n > 0 -> "$n.º cuarto"
        else -> ""
    }

    /** Pide los tres datos del partido y monta el JSON. Lanza IOException si la Euroliga tampoco responde. */
    fun game(f: Fixture): JSONObject {
        val code = f.code ?: throw IllegalStateException("sin código")
        val q = "?gamecode=$code&seasoncode=" + season()
        val header = JSONObject(Net.get(LIVE + "Header" + q))
        val box = runCatching { JSONObject(Net.get(LIVE + "Boxscore" + q)) }.getOrNull()
        val pbp = runCatching { JSONObject(Net.get(LIVE + "PlaybyPlay" + q)) }.getOrNull()
        return map(f, header, box, pbp)
    }

    fun map(f: Fixture, header: JSONObject, box: JSONObject?, pbp: JSONObject?): JSONObject {
        val live = header.optBoolean("Live", false)
        val period = header.optString("Quarter").trim().toIntOrNull() ?: pbp?.optInt("ActualQuarter") ?: 0
        val finished = !live && header.optString("GameTime") == "40:00"
        val quarters = box?.optJSONArray("ByQuarter")
        val periods = JSONArray()
        for (n in 1..4) {
            val a = quarters?.optJSONObject(0)?.opt("Quarter$n")
            val b = quarters?.optJSONObject(1)?.opt("Quarter$n")
            if (a is Number || b is Number) periods.put(JSONArray().put(a ?: JSONObject.NULL).put(b ?: JSONObject.NULL))
        }
        val stats = JSONArray()
        val sides = box?.optJSONArray("Stats")
        val h = sides?.optJSONObject(0)?.optJSONObject("totr")
        val a = sides?.optJSONObject(1)?.optJSONObject("totr")
        if (h != null && a != null) {
            fun ma(t: JSONObject, m: String, at: String) = t.optInt(m).toString() + "/" + t.optInt(at)
            listOf(Triple("Tiros de 2", "FieldGoalsMade2", "FieldGoalsAttempted2"), Triple("Triples", "FieldGoalsMade3", "FieldGoalsAttempted3"),
                Triple("Tiros libres", "FreeThrowsMade", "FreeThrowsAttempted")).forEach { (l, m, at) ->
                stats.put(JSONObject().put("label", l).put("home", ma(h, m, at)).put("away", ma(a, m, at)))
            }
            listOf("Rebotes" to "TotalRebounds", "Asistencias" to "Assistances", "Pérdidas" to "Turnovers", "Robos" to "Steals", "Tapones" to "BlocksFavour").forEach { (l, k) ->
                stats.put(JSONObject().put("label", l).put("home", h.optInt(k).toString()).put("away", a.optInt(k).toString()))
            }
        }
        val plays = JSONArray()
        if (pbp != null) {
            val all = ArrayList<JSONObject>()
            for (k in listOf("FirstQuarter", "SecondQuarter", "ThirdQuarter", "ForthQuarter", "ExtraTime")) {
                val arr = pbp.optJSONArray(k) ?: continue
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { if (PLAY.containsKey(it.optString("PLAYTYPE").trim())) all += it }
            }
            all.takeLast(15).reversed().forEach { p ->
                val who = if (!p.isNull("PLAYER")) personName(p.optString("PLAYER")) else personName(p.optString("TEAM"))
                var text = PLAY.getValue(p.optString("PLAYTYPE").trim()).replace("%", who.ifEmpty { "un jugador" })
                text += if (!p.isNull("POINTS_A") && !p.isNull("POINTS_B")) " " + p.optInt("POINTS_A") + "-" + p.optInt("POINTS_B") + "." else "."
                plays.put(JSONObject().put("t", p.optString("MARKERTIME").removePrefix("0")).put("text", text))
            }
        }
        val players = org.json.JSONArray()
        listOf(0 to "home", 1 to "away").forEach { (i, side) ->
            val list = sides?.optJSONObject(i)?.optJSONArray("PlayersStats") ?: return@forEach
            for (j in 0 until list.length()) {
                val p = list.optJSONObject(j) ?: continue
                val mins = p.optString("Minutes").split(':').firstOrNull()?.trim()?.toIntOrNull() ?: 0
                if (mins <= 0 && p.optInt("Points") <= 0) continue
                players.put(JSONObject().put("id", "bk-" + p.optString("Player_ID").trim().removePrefix("P")).put("name", personName(p.optString("Player")))
                    .put("side", side).put("pts", p.optInt("Points")).put("reb", p.optInt("TotalRebounds")).put("ast", p.optInt("Assistances"))
                    .put("min", mins).put("val", p.optInt("Valuation")))
            }
        }
        fun score(k: String, fallback: Int?): Any = header.optString(k).trim().toIntOrNull() ?: fallback ?: JSONObject.NULL
        return JSONObject()
            .put("id", "euro-" + f.code).put("team", "baskonia").put("sport", "basket").put("comp", "Euroliga").put("round", "")
            .put("status", if (live) "live" else if (finished) "final" else "scheduled")
            .put("clock", header.optString("RemainingPartialTime").removePrefix("0"))
            .put("period", period).put("periodLabel", if (live) periodLabel(period) else "")
            .put("home", JSONObject().put("name", f.home).put("short", f.home).put("score", score("ScoreA", f.homeScore)))
            .put("away", JSONObject().put("name", f.away).put("short", f.away).put("score", score("ScoreB", f.awayScore)))
            .put("periods", periods).put("stats", stats).put("plays", plays).put("players", players)
    }
}
