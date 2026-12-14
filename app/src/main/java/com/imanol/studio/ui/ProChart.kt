package com.imanol.studio.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.imanol.studio.core.Fmt
import com.imanol.studio.data.Candles

/**
 * Gráfica «profesional» de la página de un valor:
 * - línea con área o velas japonesas (verde si cierra por encima de la apertura, roja si no);
 * - medias móviles de 10 y 20 periodos;
 * - comparación en % con otro valor (por ejemplo, el S&P 500);
 * - al arrastrar el dedo, línea vertical con el precio y la fecha de ese punto.
 */
class ProChart(ctx: Context) : View(ctx) {
    var data: Candles? = null
    var color = Look.up
    var baseline: Double? = null
    var candles = false
    var averages = false
    var compare: Candles? = null
    var compareName = ""
    var decimals = 2

    private var progress = 1f
    private var touch = -1
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES }

    fun show(animate: Boolean) {
        if (animate && Look.anim) {
            progress = 0f
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 900; interpolator = DecelerateInterpolator()
                addUpdateListener { progress = it.animatedValue as Float; invalidate() }
                start()
            }
        } else progress = 1f
        invalidate()
    }

    private fun sma(v: DoubleArray, w: Int): DoubleArray? {
        if (v.size < w + 2) return null
        val out = DoubleArray(v.size) { Double.NaN }
        var sum = 0.0
        for (i in v.indices) {
            sum += v[i]
            if (i >= w) sum -= v[i - w]
            if (i >= w - 1) out[i] = sum / w
        }
        return out
    }

    /** Serie en % desde el primer punto (para comparar dos valores con precios distintos). */
    private fun pct(v: DoubleArray) = DoubleArray(v.size) { (v[it] / v[0] - 1) * 100 }

    override fun onDraw(c: Canvas) {
        val d = data ?: return
        val n = d.size
        if (n < 2) return
        val w = width.toFloat(); val h = height.toFloat()
        val top = dpf(18f); val bottom = h - dpf(8f)
        val save = c.save()
        c.clipRect(0f, 0f, w * progress, h)

        val cmp = compare?.takeIf { it.size > 1 }
        val main: DoubleArray; val other: DoubleArray?
        if (cmp != null) {
            main = pct(d.c)
            // La otra serie puede tener otro número de puntos: se reparte a lo ancho igual.
            val o = pct(cmp.c)
            other = DoubleArray(n) { o[(it.toLong() * (o.size - 1) / (n - 1)).toInt()] }
        } else { main = d.c; other = null }

        var mn = Double.MAX_VALUE; var mx = -Double.MAX_VALUE
        for (i in 0 until n) {
            if (candles && cmp == null) { mn = minOf(mn, d.l[i]); mx = maxOf(mx, d.h[i]) } else { mn = minOf(mn, main[i]); mx = maxOf(mx, main[i]) }
            other?.let { mn = minOf(mn, it[i]); mx = maxOf(mx, it[i]) }
        }
        if (cmp == null) baseline?.let { mn = minOf(mn, it); mx = maxOf(mx, it) } else { mn = minOf(mn, 0.0); mx = maxOf(mx, 0.0) }
        val rg = (mx - mn).takeIf { it > 0 } ?: 1.0
        fun y(v: Double) = (top + (bottom - top) * (1 - (v - mn) / rg)).toFloat()
        fun x(i: Int) = if (candles && cmp == null) (i + 0.5f) * w / n else i * w / (n - 1)

        // Línea discontinua: cierre anterior (o el 0 % al comparar).
        val ref = if (cmp != null) 0.0 else baseline
        if (ref != null) {
            dash.color = Look.muted; dash.strokeWidth = dpf(1f)
            dash.pathEffect = DashPathEffect(floatArrayOf(dpf(4f), dpf(4f)), 0f)
            path.reset(); path.moveTo(0f, y(ref)); path.lineTo(w, y(ref)); c.drawPath(path, dash)
        }

        if (candles && cmp == null) {
            val bw = (w / n * 0.62f).coerceAtLeast(dpf(1.5f))
            for (i in 0 until n) {
                val up = d.c[i] >= d.o[i]
                fill.color = if (up) Look.up else Look.down
                line.color = fill.color; line.strokeWidth = dpf(1.2f)
                val cx = x(i)
                c.drawLine(cx, y(d.h[i]), cx, y(d.l[i]), line)
                val t = y(maxOf(d.o[i], d.c[i])); val b = y(minOf(d.o[i], d.c[i]))
                rect.set(cx - bw / 2, t, cx + bw / 2, maxOf(b, t + dpf(1.5f)))
                c.drawRect(rect, fill)
            }
        } else {
            path.reset()
            for (i in 0 until n) if (i == 0) path.moveTo(x(i), y(main[i])) else path.lineTo(x(i), y(main[i]))
            if (cmp == null) {
                val area = Path(path).apply { lineTo(w, h); lineTo(0f, h); close() }
                fill.color = color; fill.alpha = 36
                c.drawPath(area, fill)
            }
            line.color = color; line.strokeWidth = dpf(2.5f)
            c.drawPath(path, line)
        }

        if (other != null) {
            path.reset()
            for (i in 0 until n) if (i == 0) path.moveTo(x(i), y(other[i])) else path.lineTo(x(i), y(other[i]))
            line.color = Look.muted; line.strokeWidth = dpf(2f)
            c.drawPath(path, line)
        }

        if (averages && cmp == null) {
            listOf(sma(d.c, 10) to Look.ink, sma(d.c, 20) to Look.muted).forEach { (s, col) ->
                s ?: return@forEach
                path.reset()
                var started = false
                for (i in 0 until n) {
                    if (s[i].isNaN()) continue
                    if (!started) { path.moveTo(x(i), y(s[i])); started = true } else path.lineTo(x(i), y(s[i]))
                }
                line.color = col; line.strokeWidth = dpf(1.5f); line.alpha = 210
                c.drawPath(path, line)
                line.alpha = 255
            }
        }
        c.restoreToCount(save)

        // Leyenda pequeña arriba a la izquierda.
        label.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, Look.base * 0.55f, resources.displayMetrics)
        label.typeface = Look.medium
        var lx = 0f
        fun legend(text: String, col: Int) {
            label.color = col
            c.drawText(text, lx, label.textSize, label)
            lx += label.measureText(text) + dpf(12f)
        }
        if (cmp != null) { legend("━ Este valor", color); legend("━ $compareName", Look.muted) }
        else if (averages) { legend("━ Media 10", Look.ink); legend("━ Media 20", Look.muted) }

        // Cruz al tocar: línea vertical, punto y burbuja con el dato.
        if (touch in 0 until n) {
            val cx = x(touch)
            dash.color = Look.ink; dash.pathEffect = null; dash.strokeWidth = dpf(1f)
            c.drawLine(cx, top - dpf(4f), cx, bottom, dash)
            val v = main[touch]
            fill.color = Look.ink; fill.alpha = 255
            c.drawCircle(cx, y(v), dpf(4.5f), fill)
            val txt = buildString {
                if (cmp != null) append(Fmt.pct(v)).append(" · ").append(compareName).append(" ").append(Fmt.pct(other!![touch]))
                else if (candles) append("A ").append(Fmt.num(d.o[touch], decimals)).append("  C ").append(Fmt.num(d.c[touch], decimals))
                else append(Fmt.num(v, decimals))
                val t = when3(d.t[touch])
                if (t.isNotEmpty()) append("  ·  ").append(t)
            }
            label.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, Look.base * 0.65f, resources.displayMetrics)
            label.typeface = Look.bold
            val tw = label.measureText(txt) + dpf(16f)
            val bx = (cx - tw / 2).coerceIn(0f, w - tw)
            rect.set(bx, 0f, bx + tw, label.textSize + dpf(10f))
            fill.color = Look.toastBg
            c.drawRoundRect(rect, dpf(8f), dpf(8f), fill)
            label.color = Look.ink
            c.drawText(txt, bx + dpf(8f), label.textSize + dpf(3f), label)
        }
    }

    /** «2026-12-11 15:30:00» → «11/12 15:30»; «2026-12-11» → «11/12/2026». */
    private fun when3(t: String): String {
        if (t.length < 10) return t
        val dmy = t.substring(8, 10) + "/" + t.substring(5, 7)
        return if (t.length >= 16) dmy + " " + t.substring(11, 16) else dmy + "/" + t.substring(0, 4)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val n = data?.size ?: return false
        if (n < 2) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                touch = if (candles && compare == null) (e.x / width * n).toInt().coerceIn(0, n - 1)
                else Math.round(e.x / width * (n - 1)).coerceIn(0, n - 1)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { touch = -1; invalidate() }
        }
        return true
    }
}
