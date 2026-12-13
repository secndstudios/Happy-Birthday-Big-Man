package com.imanol.studio.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsersTest {
    private fun fixture(name: String) = javaClass.getResource("/fixtures/$name")!!.readText()

    @Test fun noticias_descartaRotasYOrdenaPorHora() {
        val t = Parsers.news(fixture("news.json"))
        assertEquals(listOf("c", "a", "d"), t.data.map { it.id })
        assertEquals("Titular con espacios", t.data[1].title)
        assertTrue(t.data.first { it.id == "d" }.politics)
        assertNull(t.data[1].team)
        assertTrue(t.updated > 0)
    }

    @Test fun bolsa_calculaCambioYToleraCamposQueFaltan() {
        val q = Parsers.quotes(fixture("quotes.json")).data
        assertEquals(2, q.size)
        val ibex = q[0]
        assertEquals(104.0, ibex.change, 0.001)
        assertEquals(0.8403, ibex.pct, 0.001)
        assertEquals(3, ibex.series["1D"]!!.size)
        val brent = q[1]
        assertTrue(brent.pct < 0)
        assertNull(brent.open)
        assertEquals("idx", brent.kind)
        assertTrue(brent.series.isEmpty())
    }

    @Test fun plantillas_saltanJugadoresSinId() {
        val teams = Parsers.teams(fixture("players.json"))
        assertEquals(2, teams.size)
        assertEquals(1, teams[0].players.size)
        assertEquals("baskonia", teams[0].players[0].team)
        assertEquals("football", teams[1].sport)
    }

    @Test fun temporada_baloncestoCompleta() {
        val s = Parsers.seasons(fixture("seasons.json"))["bk-1"]!!["acb"]!!
        assertEquals("basket", s.sport)
        assertEquals(15.2, s["pts"]!!, 0.0)
        assertEquals(167.0, s["ptsTotal"]!!, 0.0)
        assertEquals(1, s.last.size)
        assertEquals(21.0, s.last[0].line["pts"]!!, 0.0)
        assertTrue(s.last[0].home)
    }

    @Test fun temporada_futbolSoloLoQueDaLaFuente() {
        val s = Parsers.seasons(fixture("seasons.json"))["al-1"]!!["liga"]!!
        assertEquals(4.0, s["cleanSheets"]!!, 0.0)
        // football-data.org no da asistencias ni titularidades aquí: deben quedar en null, no en 0.
        assertNull(s["assists"])
        assertNull(s["starts"])
        assertNull(s["goals"])
        assertEquals(0.0, s.last[0].line["conceded"]!!, 0.0)
    }

    @Test fun directo_cuartosIncompletosYElementosRotos() {
        val games = Parsers.live(fixture("live.json")).data
        assertEquals(2, games.size)
        val g = games[0]
        assertEquals("live", g.status)
        assertEquals("Olympiacos", g.away.short)
        assertEquals(4, g.periods.size)
        assertEquals(16, g.periods[3].first)
        assertNull(g.periods[3].second)
        assertEquals(1, g.stats.size)
        assertEquals("Triple de Howard.", g.plays[0].text)
        assertNull(games[1].home.score)
        assertEquals("scheduled", games[1].status)
    }

    @Test fun calendario_ordenadoYConTeleEnAbierto() {
        val f = Parsers.fixtures(fixture("fixtures.json")).data
        assertEquals(2, f.size)
        assertEquals("baskonia", f[0].team)
        assertEquals(true, f[1].freeTv)
        assertNull(f[0].freeTv)
    }

    @Test fun hora_malFormadaNoRompe() {
        assertEquals(0L, Parsers.time("ayer por la tarde"))
        assertEquals(0L, Parsers.time(null))
        assertFalse(Parsers.time("2026-12-13T08:11:00+01:00") == 0L)
    }
}
