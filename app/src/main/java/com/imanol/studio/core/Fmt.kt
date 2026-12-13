package com.imanol.studio.core

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/** Números, fechas y frases en español de España. */
object Fmt {
    val ES: Locale = Locale.forLanguageTag("es-ES")
    private val SYM = DecimalFormatSymbols(ES)
    private val formats = HashMap<Int, DecimalFormat>()
    var zone: ZoneId = ZoneId.of("Europe/Madrid")

    /** 12.480,6: siempre con punto de miles, también en números de 4 cifras. */
    fun num(v: Double, decimals: Int): String {
        val f = formats.getOrPut(decimals) {
            DecimalFormat(if (decimals > 0) "#,##0." + "0".repeat(decimals) else "#,##0", SYM).apply { isGroupingUsed = true }
        }
        val s = f.format(abs(v))
        return if (v < 0 && s.any { it in '1'..'9' }) "−$s" else s
    }

    fun price(v: Double, decimals: Int, currency: String): String =
        num(v, decimals) + if (currency.isNotEmpty()) " $currency" else ""

    fun signed(v: Double, decimals: Int): String = (if (v > 0) "+" else if (v < 0) "−" else "") + num(abs(v), decimals)

    fun pct(v: Double): String = signed(v, 2) + " %"

    /** Para TalkBack: «sube 0,84 por ciento». */
    fun pctSpoken(v: Double): String = when {
        v > 0 -> "sube " + num(v, 2) + " por ciento"
        v < 0 -> "baja " + num(-v, 2) + " por ciento"
        else -> "sin cambios"
    }

    fun one(v: Double): String = num(v, 1)

    fun int(v: Double): String = num(v, 0)

    private val HM = DateTimeFormatter.ofPattern("H:mm", ES)
    private val WEEKDAY = DateTimeFormatter.ofPattern("EEEE", ES)
    private val DAY_MONTH = DateTimeFormatter.ofPattern("d 'de' MMMM", ES)
    private val SHORT = DateTimeFormatter.ofPattern("d MMM", ES)

    fun hm(t: Long): String = HM.format(Instant.ofEpochMilli(t).atZone(zone))

    /** «hoy 8:11», «ayer 23:16», «sábado 11:05» o «3 dic». */
    fun ago(t: Long, now: Long = System.currentTimeMillis()): String {
        if (t <= 0) return ""
        val z = Instant.ofEpochMilli(t).atZone(zone)
        val days = ChronoUnit.DAYS.between(z.toLocalDate(), Instant.ofEpochMilli(now).atZone(zone).toLocalDate())
        return when {
            days == 0L -> "hoy " + HM.format(z)
            days == 1L -> "ayer " + HM.format(z)
            days in 2..6 -> WEEKDAY.format(z) + " " + HM.format(z)
            else -> SHORT.format(z).replace(".", "")
        }
    }

    /** «Miércoles 16 de diciembre, 18:00» (o «Hoy, 18:00» / «Mañana, 18:00»). */
    fun matchTime(t: Long, now: Long = System.currentTimeMillis()): String {
        val z = Instant.ofEpochMilli(t).atZone(zone)
        val days = ChronoUnit.DAYS.between(Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), z.toLocalDate())
        val day = when (days) {
            0L -> "Hoy"
            1L -> "Mañana"
            else -> cap(WEEKDAY.format(z)) + " " + DAY_MONTH.format(z)
        }
        return day + ", " + HM.format(z)
    }

    /** «Domingo 13 de diciembre». */
    fun today(now: Long = System.currentTimeMillis()): String {
        val d = Instant.ofEpochMilli(now).atZone(zone)
        return cap(WEEKDAY.format(d)) + " " + DAY_MONTH.format(d)
    }

    fun greeting(now: Long = System.currentTimeMillis()): String {
        val h = Instant.ofEpochMilli(now).atZone(zone).hour
        val g = when (h) {
            in 6..13 -> "Buenos días"
            in 14..20 -> "Buenas tardes"
            else -> "Buenas noches"
        }
        return "$g, papá"
    }

    fun isToday(t: Long, now: Long = System.currentTimeMillis()): Boolean =
        Instant.ofEpochMilli(t).atZone(zone).toLocalDate() == LocalDate.now(zone).let { Instant.ofEpochMilli(now).atZone(zone).toLocalDate() }

    fun cap(s: String): String = s.replaceFirstChar { it.titlecase(ES) }

    /** Iniciales para el avatar: «Markus Howard» → «MH». */
    fun initials(name: String): String =
        name.split(' ', '.', '-').filter { it.isNotBlank() && it[0].isLetter() }.take(2).joinToString("") { it[0].uppercase(ES) }.ifEmpty { "?" }

    /** Quita tildes y pasa a minúsculas para buscar. */
    fun norm(s: String): String =
        java.text.Normalizer.normalize(s.lowercase(ES), java.text.Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
}
