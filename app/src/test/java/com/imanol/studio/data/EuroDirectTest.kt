package com.imanol.studio.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Marcador directo de la Euroliga con respuestas reales guardadas (Baskonia–Olympiacos, jornada 1). */
class EuroDirectTest {
    private fun fx(n: String) = JSONObject(javaClass.getResource("/fixtures/$n")!!.readText())

    @Test fun marcadorFinalCompleto() {
        val f = Fixture("baskonia", "Euroliga", "Baskonia", "Olympiacos", 0L, null, code = 5)
        val g = EuroDirect.map(f, fx("euro_header.json"), fx("euro_boxscore.json"), fx("euro_playbyplay.json"))
        val parsed = Parsers.live(JSONObject().put("games", org.json.JSONArray().put(g)).toString()).data.single()
        assertEquals("final", parsed.status)
        assertEquals(89, parsed.home.score)
        assertEquals(106, parsed.away.score)
        assertEquals(4, parsed.periods.size)
        assertEquals(89, parsed.periods.sumOf { it.first ?: 0 })
        assertEquals("16/44", parsed.stats.first { it.label == "Triples" }.home)
        assertEquals("Final del partido.", parsed.plays.first().text)
        assertTrue(parsed.plays.size <= 15)
        // Pestaña «Jugadores»: los de los dos equipos, con su lado.
        assertTrue(parsed.players.any { it.side == "home" && it.name == "Markus Howard" && it.pts == 9 })
        assertTrue(parsed.players.any { it.side == "away" })
    }

    @Test fun nombresYTemporada() {
        assertEquals("Markus Howard", EuroDirect.personName("HOWARD, MARKUS"))
        assertEquals("A.J. Lawson", EuroDirect.personName("LAWSON, A.J."))
        assertEquals("E2026", EuroDirect.season(LocalDate.of(2026, 12, 13)))
        assertEquals("E2026", EuroDirect.season(LocalDate.of(2027, 3, 1)))
    }
}
