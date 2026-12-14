package com.imanol.studio.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.imanol.studio.MainActivity
import com.imanol.studio.R
import com.imanol.studio.StudioApp
import com.imanol.studio.core.Config
import com.imanol.studio.core.Fmt
import com.imanol.studio.core.Net
import com.imanol.studio.core.Prefs
import com.imanol.studio.data.LiveGame
import com.imanol.studio.data.Parsers
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Avisos con WorkManager y notificaciones locales. Para no gastar batería:
 * - una comprobación cada 15 min (lo mínimo que permite Android), solo con red y solo si hay algún aviso activo;
 * - durante un partido, otra cada 2 minutos hasta que acaba;
 * - si un partido empieza en menos de una hora, una comprobación justo a su hora.
 */
object Alerts {
    private const val CHANNEL = "avisos"
    private const val PERIODIC = "avisos"
    private const val SOON = "avisos-pronto"
    private val KEYS = listOf("aStart", "aFinal", "aQuarter", "aBreaking", "aMarket", "aPlayer")

    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun setup(ctx: Context, prefs: Prefs) {
        val wm = WorkManager.getInstance(ctx)
        if (KEYS.none { prefs.on(it) }) {
            wm.cancelUniqueWork(PERIODIC)
            return
        }
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Avisos", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Partidos, Mis jugadores, bolsa y noticias de última hora"
            })
        }
        wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AlertsWorker>(15, TimeUnit.MINUTES).setConstraints(network).build())
    }

    fun checkIn(ctx: Context, minutes: Long) {
        WorkManager.getInstance(ctx).enqueueUniqueWork(SOON, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<AlertsWorker>().setInitialDelay(minutes.coerceAtLeast(1), TimeUnit.MINUTES).setConstraints(network).build())
    }

    fun notify(ctx: Context, key: String, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = android.app.Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(android.app.Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(key.hashCode(), n)
    }
}

class AlertsWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    private val app get() = applicationContext as StudioApp
    private val prefs get() = app.prefs
    private val st by lazy { applicationContext.getSharedPreferences("avisos", Context.MODE_PRIVATE) }

    override fun doWork(): Result {
        var again: Long? = null
        runCatching { again = matches() }
        runCatching { market() }
        runCatching { breaking() }
        again?.let { Alerts.checkIn(applicationContext, it) }
        return Result.success()
    }

    /** Del Worker y, si está bloqueado, de la copia en GitHub Pages. */
    private fun get(path: String, copy: String): String {
        for (base in Config.API_URLS) {
            try { return Net.get(base + path, 6_000) } catch (_: java.io.IOException) {}
        }
        return Net.get(Config.PAGES_URL + "/api/" + copy)
    }

    private fun mine(team: String) = (team == "baskonia" && prefs.on("favB")) || (team == "alaves" && prefs.on("favA"))

    /** Devuelve en cuántos minutos hay que volver a mirar (null si no hace falta antes de 15 min). */
    private fun matches(): Long? {
        if (listOf("aStart", "aFinal", "aQuarter", "aPlayer").none { prefs.on(it) }) return null
        val games = Parsers.live(get("/live", "live.json")).data.filter { mine(it.team) }
        var next: Long? = null
        for (g in games) {
            val key = "g:" + g.id
            val (prevStatus, prevPeriod) = (st.getString(key, "|0") ?: "|0").split('|').let { it[0] to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
            val score = "${g.home.name} ${g.home.score ?: 0} – ${g.away.score ?: 0} ${g.away.name}"
            if (g.status == "live") {
                next = 2
                if (prevStatus != "live" && prefs.on("aStart")) Alerts.notify(applicationContext, key + ":start", "Empieza el partido", "${g.home.name} – ${g.away.name} (${g.comp})")
                if (prevStatus == "live" && g.period > prevPeriod && prevPeriod > 0 && prefs.on("aQuarter"))
                    Alerts.notify(applicationContext, key + ":p$prevPeriod", "Fin del " + periodName(g, prevPeriod), score)
            }
            if (g.status == "final" && prevStatus == "live") {
                if (prefs.on("aFinal")) Alerts.notify(applicationContext, key + ":final", "Final del partido", score)
                if (prefs.on("aPlayer")) playersSummary(g)?.let { Alerts.notify(applicationContext, key + ":players", "Mis jugadores", it) }
            }
            st.edit().putString(key, g.status + "|" + g.period).apply()
        }
        // Partido que empieza pronto: mirar justo a su hora.
        val fixtures = Parsers.fixtures(get("/fixtures", "fixtures.json")).data.filter { mine(it.team) && it.homeScore == null }
        val now = System.currentTimeMillis()
        fixtures.map { (it.time - now) / 60_000 }.filter { it in 0..60 }.minOrNull()?.let { mins -> next = minOf(next ?: Long.MAX_VALUE, mins + 1) }
        return next
    }

    private fun periodName(g: LiveGame, n: Int) = if (g.sport == "football") (if (n == 1) "primer tiempo" else "segundo tiempo") else (if (n == 1 || n == 3) "$n.er cuarto" else "$n.º cuarto")

    private fun playersSummary(g: LiveGame): String? {
        val follow = prefs.follow.toSet()
        val lines = g.players.filter { it.id in follow }
        if (lines.isEmpty()) return null
        return lines.joinToString("\n") { "${it.name}: ${it.pts} puntos, ${it.reb} rebotes, ${it.ast} asistencias, ${it.min} minutos." }
    }

    /** Bolsa: un aviso al día por valor fijado que suba o baje más de un 2 %. */
    private fun market() {
        if (!prefs.on("aMarket") || prefs.pins.isEmpty()) return
        val quotes = Parsers.quotes(get("/quotes?symbols=" + URLEncoder.encode(prefs.pins.joinToString(","), "UTF-8"), "quotes.json")).data
        val today = java.time.LocalDate.now().toString()
        for (q in quotes) {
            if (abs(q.pct) < 2) continue
            val key = "m:" + q.id + ":" + today
            if (st.getBoolean(key, false)) continue
            st.edit().putBoolean(key, true).apply()
            Alerts.notify(applicationContext, key, "Bolsa: ${q.name}", "${q.name} ${if (q.pct > 0) "sube" else "baja"} un ${Fmt.num(abs(q.pct), 2)} % hoy (${Fmt.price(q.price, q.decimals, q.currency)}).")
        }
    }

    /** Última hora: noticias nuevas del Baskonia o del Alavés. La primera vez solo se apunta la hora. */
    private fun breaking() {
        if (!prefs.on("aBreaking")) return
        val news = Parsers.news(runCatching { get("/news", "") }.getOrNull()?.takeIf { it.contains("items") } ?: Net.get(Config.NEWS_URL)).data.filter { it.team != null && mine(it.team) }
        val last = st.getLong("news", 0)
        val newest = news.maxOfOrNull { it.time } ?: return
        if (last > 0) news.filter { it.time > last }.take(2).forEach { Alerts.notify(applicationContext, "n:" + it.id, "Última hora · " + it.tag, it.title) }
        st.edit().putLong("news", maxOf(last, newest)).apply()
    }
}
