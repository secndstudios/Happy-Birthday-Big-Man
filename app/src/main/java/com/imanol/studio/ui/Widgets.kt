package com.imanol.studio.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator

/** Interruptor propio: la bola se desliza (220 ms). */
class SwitchView(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private var pos = 0f
    private var anim: ValueAnimator? = null

    fun setChecked(on: Boolean, animate: Boolean) {
        val target = if (on) 1f else 0f
        anim?.cancel()
        if (animate && Look.anim) {
            anim = ValueAnimator.ofFloat(pos, target).apply {
                duration = 220
                interpolator = PathInterpolator(0.2f, 0.8f, 0.2f, 1f)
                addUpdateListener { pos = it.animatedValue as Float; invalidate() }
                start()
            }
        } else { pos = target; invalidate() }
    }

    override fun onDraw(c: Canvas) {
        val h = height.toFloat(); val w = width.toFloat()
        track.color = blend(Look.switchOff, Look.ink, pos)
        r.set(0f, 0f, w, h)
        c.drawRoundRect(r, h / 2, h / 2, track)
        val k = h - dpf(8f)
        val x = dpf(4f) + (w - k - dpf(8f)) * pos
        knob.color = blend(0xFFFFFFFF.toInt(), Look.bg, pos)
        c.drawCircle(x + k / 2, h / 2, k / 2, knob)
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(s: Int) = ((a shr s and 0xFF) + ((b shr s and 0xFF) - (a shr s and 0xFF)) * t).toInt() shl s
        return ch(24) or ch(16) or ch(8) or ch(0)
    }
}

/** Punto «en directo» que late (1,6 s). Quieto si las animaciones están apagadas. */
class LiveDot(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var pulse: ObjectAnimator? = null

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    override fun onDraw(c: Canvas) {
        p.color = Look.ink
        c.drawCircle(width / 2f, height / 2f, width / 2f, p)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!Look.anim) return
        pulse = ObjectAnimator.ofFloat(this, "alpha", 1f, 0.2f).apply {
            duration = 800
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { val s = 0.7f + 0.3f * (it.animatedValue as Float - 0.2f) / 0.8f; scaleX = s; scaleY = s }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        pulse?.cancel(); pulse = null
        super.onDetachedFromWindow()
    }
}

/**
 * Gráfica de línea con área. Opcionalmente, línea discontinua del cierre anterior.
 * La línea se dibuja de izquierda a derecha al aparecer (1 s).
 */
class LineChartView(ctx: Context) : View(ctx) {
    var values: DoubleArray = DoubleArray(0)
    var color: Int = Look.up
    var baseline: Double? = null
    var area = true
    var strokeDp = 2.5f
    var padDp = 10f

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    private val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val path = Path()
    private val partial = Path()
    private val areaPath = Path()
    private val dash = Path()
    private var progress = 1f

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES }

    fun set(v: DoubleArray, c: Int, base: Double? = null, animate: Boolean = Enter.fresh) {
        values = v; color = c; baseline = base
        if (Look.anim && animate) {
            progress = 0f
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1000; startDelay = 100
                interpolator = DecelerateInterpolator()
                addUpdateListener { progress = it.animatedValue as Float; invalidate() }
                start()
            }
        } else progress = 1f
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val n = values.size
        if (n < 2) return
        val w = width.toFloat(); val h = height.toFloat(); val pad = dpf(padDp)
        var mn = values.min(); var mx = values.max()
        baseline?.let { mn = minOf(mn, it); mx = maxOf(mx, it) }
        val rg = (mx - mn).takeIf { it > 0 } ?: 1.0
        fun y(v: Double) = (pad + (h - 2 * pad) * (1 - (v - mn) / rg)).toFloat()
        path.reset()
        for (i in 0 until n) {
            val x = i * w / (n - 1)
            if (i == 0) path.moveTo(x, y(values[i])) else path.lineTo(x, y(values[i]))
        }
        baseline?.let {
            basePaint.color = Look.muted
            basePaint.strokeWidth = dpf(1f)
            basePaint.pathEffect = DashPathEffect(floatArrayOf(dpf(4f), dpf(4f)), 0f)
            // Con drawPath la línea discontinua sale bien también en Android 8.
            dash.reset(); dash.moveTo(0f, y(it)); dash.lineTo(w, y(it))
            c.drawPath(dash, basePaint)
        }
        if (area) {
            areaPath.set(path)
            areaPath.lineTo(w, h); areaPath.lineTo(0f, h); areaPath.close()
            areaPaint.color = color
            areaPaint.alpha = (0.14f * 255 * progress).toInt()
            c.drawPath(areaPath, areaPaint)
        }
        linePaint.color = color
        linePaint.strokeWidth = dpf(strokeDp)
        if (progress >= 1f) c.drawPath(path, linePaint)
        else {
            val pm = PathMeasure(path, false)
            partial.reset()
            pm.getSegment(0f, pm.length * progress, partial, true)
            c.drawPath(partial, linePaint)
        }
    }
}

/**
 * Texto de una sola línea que reduce la letra solo si no cabe (saludo, selectores).
 * Nunca baja de minSp, para que siga siendo legible.
 */
class FitText(ctx: Context, private val minSp: Float = 13f) : android.widget.TextView(ctx) {
    private var natural = 0f

    init {
        maxLines = 1
        isSingleLine = true
    }

    private var inner = false

    override fun setTextSize(unit: Int, size: Float) {
        super.setTextSize(unit, size)
        if (!inner) natural = textSize
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val mode = MeasureSpec.getMode(widthMeasureSpec)
        val avail = MeasureSpec.getSize(widthMeasureSpec) - compoundPaddingLeft - compoundPaddingRight
        if (mode != MeasureSpec.UNSPECIFIED && avail > 0 && natural > 0f) {
            val minPx = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, minSp, resources.displayMetrics)
            val p = android.graphics.Paint(paint)
            var size = natural
            p.textSize = size
            val s = text.toString()
            while (size > minPx && p.measureText(s) > avail) {
                size -= 1f
                p.textSize = size
            }
            if (size != paint.textSize) {
                inner = true
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size)
                inner = false
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

/** Cuenta atrás en rojo hasta el partido («Faltan 2 d 03:12:45»). Se actualiza cada segundo mientras se ve. */
class Countdown(ctx: Context, private val target: Long) : android.widget.TextView(ctx) {
    private val tick = object : Runnable {
        override fun run() { update(); postDelayed(this, 1000) }
    }

    init {
        setTextColor(Look.down)
        typeface = Look.mono
        letterSpacing = -0.02f
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, Look.base * 0.8f)
        includeFontPadding = false
        update()
    }

    private fun update() {
        val left = (target - System.currentTimeMillis()) / 1000
        text = when {
            left <= 0 -> "¡Empieza ya!"
            else -> {
                val d = left / 86400; val h = left % 86400 / 3600; val m = left % 3600 / 60; val sec = left % 60
                "Faltan " + (if (d > 0) "$d d " else "") + "%02d:%02d:%02d".format(h, m, sec)
            }
        }
        // TalkBack: frase entera, sin los segundos.
        val d = left / 86400; val h = left % 86400 / 3600; val m = left % 3600 / 60
        contentDescription = if (left <= 0) "Empieza ya" else "Faltan " + (if (d > 0) "$d días, " else "") + "$h horas y $m minutos"
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }
}

/**
 * Carrusel horizontal que avanza solo cada 4 s y vuelve al principio. Se para al tocarlo
 * y no se mueve con las animaciones apagadas.
 */
class AutoCarousel(ctx: Context) : android.widget.HorizontalScrollView(ctx) {
    val row = android.widget.LinearLayout(ctx).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
    private var index = 0
    private var held = false
    private val step = object : Runnable {
        override fun run() {
            if (!held && row.childCount > 1) {
                index = (index + 1) % row.childCount
                smoothScrollTo(row.getChildAt(index).left - paddingLeft, 0)
            }
            postDelayed(this, 4000)
        }
    }

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        clipToPadding = false
        addView(row)
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (Look.anim) postDelayed(step, 4000) }
    override fun onDetachedFromWindow() { removeCallbacks(step); super.onDetachedFromWindow() }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: android.view.MotionEvent): Boolean {
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> held = true
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                held = false
                // Sigue desde la tarjeta que se ve ahora.
                index = (0 until row.childCount).minByOrNull { kotlin.math.abs(row.getChildAt(it).left - scrollX) } ?: 0
            }
        }
        return super.onTouchEvent(ev)
    }
}
