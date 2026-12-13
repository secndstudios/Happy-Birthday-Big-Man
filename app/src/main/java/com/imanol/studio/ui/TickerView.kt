package com.imanol.studio.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.max

/**
 * Cinta de bolsa: se mueve sola en bucle infinito y se para al tocarla.
 * Un toque abre el valor; arrastrar la mueve a mano. Vuelve a moverse a los 2 s de soltarla.
 * Se pinta a mano (sin una vista por valor) para que no pese.
 */
class TickerView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs), Choreographer.FrameCallback {

    class Item(val id: String, val name: String, val price: String, val change: String, val color: Int, val spoken: String)

    var onPick: ((String) -> Unit)? = null
    /** Tamaño de la letra respecto a la base (la cinta de bolsa usa 0,68). */
    var em = 0.68f
    /** Segundos que tarda una vuelta por cada elemento. */
    var secondsPerItem = 4.5f
    var label = "Cinta de bolsa"

    private var items: List<Item> = emptyList()
    private val starts = ArrayList<Float>()
    private val ends = ArrayList<Float>()
    private var total = 0f
    private var offset = 0f
    private var lastFrame = 0L
    private var running = false
    private var held = false
    private var downX = 0f
    private var lastX = 0f
    private var dragging = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop

    private val name = Paint(Paint.ANTI_ALIAS_FLAG)
    private val price = Paint(Paint.ANTI_ALIAS_FLAG)
    private val change = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sep = Paint()
    private val resumeLater = Runnable { held = false; update() }

    init {
        isClickable = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    fun setItems(list: List<Item>) {
        items = list
        val size = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, Look.base * em, resources.displayMetrics)
        name.textSize = size; name.typeface = Look.bold
        price.textSize = size; price.typeface = Look.regular
        change.textSize = size; change.typeface = Look.bold
        sep.color = Look.line
        starts.clear(); ends.clear()
        val padH = dpf(12f); val gap = dpf(6f)
        var x = 0f
        for (it in list) {
            starts += x
            x += padH + name.measureText(it.name) + gap + price.measureText(it.price) + gap + change.measureText(it.change) + padH
            ends += x
        }
        total = x
        contentDescription = label + ". " + list.joinToString(". ") { it.spoken }
        invalidate()
        update()
    }

    override fun onDraw(c: Canvas) {
        if (total <= 0f) return
        val padH = dpf(12f); val gap = dpf(6f)
        val base = height / 2f - (name.descent() + name.ascent()) / 2f
        name.color = Look.ink; price.color = Look.ink
        var start = offset
        while (start < width) {
            for (i in items.indices) {
                val x0 = start + starts[i]
                val x1 = start + ends[i]
                if (x1 < 0 || x0 > width) continue
                val it = items[i]
                var x = x0 + padH
                c.drawText(it.name, x, base, name); x += name.measureText(it.name) + gap
                c.drawText(it.price, x, base, price); x += price.measureText(it.price) + gap
                change.color = it.color
                c.drawText(it.change, x, base, change)
                c.drawRect(x1 - 1f, 0f, x1, height.toFloat(), sep)
            }
            start += total
        }
    }

    // ---------- Movimiento ----------
    private fun shouldRun() = Look.anim && !held && total > width && isAttachedToWindow && windowVisibility == VISIBLE && isShown

    private fun update() {
        val run = shouldRun()
        if (run && !running) { running = true; lastFrame = 0L; Choreographer.getInstance().postFrameCallback(this) }
        if (!run && running) { running = false; Choreographer.getInstance().removeFrameCallback(this) }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        if (lastFrame != 0L) {
            val dt = (frameTimeNanos - lastFrame) / 1e9f
            val seconds = max(20f, items.size * secondsPerItem)
            move(-total / seconds * dt)
        }
        lastFrame = frameTimeNanos
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun move(dx: Float) {
        offset += dx
        while (offset <= -total) offset += total
        while (offset > 0) offset -= total
        invalidate()
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); update() }
    override fun onDetachedFromWindow() { removeCallbacks(resumeLater); running = false; Choreographer.getInstance().removeFrameCallback(this); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(v: Int) { super.onWindowVisibilityChanged(v); update() }
    override fun onVisibilityChanged(changedView: View, visibility: Int) { super.onVisibilityChanged(changedView, visibility); update() }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); update() }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(resumeLater)
                held = true; update()
                downX = e.x; lastX = e.x; dragging = false
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && abs(e.x - downX) > slop) dragging = true
                if (dragging && total > 0) move(e.x - lastX)
                lastX = e.x
            }
            MotionEvent.ACTION_UP -> {
                if (!dragging) pick(e.x)
                postDelayed(resumeLater, 2000)
            }
            MotionEvent.ACTION_CANCEL -> postDelayed(resumeLater, 2000)
        }
        return true
    }

    private fun pick(x: Float) {
        if (total <= 0f) return
        var p = (x - offset) % total
        if (p < 0) p += total
        val i = ends.indexOfFirst { p < it }
        if (i >= 0) onPick?.invoke(items[i].id)
    }

    /** TalkBack: el doble toque abre la bolsa completa (id vacío). */
    override fun performClick(): Boolean {
        super.performClick()
        onPick?.invoke("")
        return true
    }
}
