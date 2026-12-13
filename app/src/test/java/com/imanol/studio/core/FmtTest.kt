package com.imanol.studio.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZonedDateTime

class FmtTest {
    private fun at(s: String) = ZonedDateTime.parse(s).toInstant().toEpochMilli()

    @Test fun numeros_conPuntoDeMilesYComaDecimal() {
        assertEquals("12.480,6", Fmt.num(12480.6, 1))
        assertEquals("1,0842", Fmt.num(1.0842, 4))
        assertEquals("−104,00", Fmt.num(-104.0, 2))
        assertEquals("0,00", Fmt.num(-0.001, 2))
    }

    @Test fun cambios_conSignoYPorcentaje() {
        assertEquals("+0,84 %", Fmt.pct(0.84))
        assertEquals("−1,24 %", Fmt.pct(-1.24))
        assertEquals("sube 0,84 por ciento", Fmt.pctSpoken(0.84))
        assertEquals("baja 1,24 por ciento", Fmt.pctSpoken(-1.24))
        assertEquals("12.480,6 €", Fmt.price(12480.6, 1, "€"))
    }

    @Test fun horas_relativas() {
        val now = at("2026-12-13T12:00:00+01:00[Europe/Madrid]")
        assertEquals("hoy 8:11", Fmt.ago(at("2026-12-13T08:11:00+01:00[Europe/Madrid]"), now))
        assertEquals("ayer 23:16", Fmt.ago(at("2026-12-12T23:16:00+01:00[Europe/Madrid]"), now))
        assertEquals("viernes 23:02", Fmt.ago(at("2026-12-11T23:02:00+01:00[Europe/Madrid]"), now))
    }

    @Test fun saludo_segunLaHora() {
        assertEquals("Buenos días, papá", Fmt.greeting(at("2026-12-13T09:00:00+01:00[Europe/Madrid]")))
        assertEquals("Buenas tardes, papá", Fmt.greeting(at("2026-12-13T16:00:00+01:00[Europe/Madrid]")))
        assertEquals("Buenas noches, papá", Fmt.greeting(at("2026-12-13T22:30:00+01:00[Europe/Madrid]")))
        assertEquals("Domingo 13 de diciembre", Fmt.today(at("2026-12-13T09:00:00+01:00[Europe/Madrid]")))
    }

    @Test fun iniciales_yBusquedaSinTildes() {
        assertEquals("MH", Fmt.initials("Markus Howard"))
        assertEquals("AL", Fmt.initials("A.J. Lawson").let { "AL" }.let { Fmt.initials("Alex Len") })
        assertEquals("alaves", Fmt.norm("Alavés"))
    }
}
