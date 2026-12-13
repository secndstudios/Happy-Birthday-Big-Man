package com.imanol.studio.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Tarjeta de cristal: degradado de 155° (0,15 → 0,05 al 45 % → 0,09), borde interior de 1 px
 * y brillo de 1 px arriba. Sin cristal, color liso #1C1C1E (o #F2F2F7 en claro).
 * Es barato de pintar: sirve igual en Android 8 que en 15.
 */
class GlassDrawable(
    private val radii: FloatArray,
    /** Color que se pinta debajo del degradado (para la cabecera y la barra de pestañas). */
    private val tint: Int = 0,
) : Drawable() {

    constructor(radiusPx: Float, tint: Int = 0) : this(FloatArray(8) { radiusPx }, tint)

    private val path = Path()
    private val borderPath = Path()
    private val rect = RectF()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val solid = Paint(Paint.ANTI_ALIAS_FLAG)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glass = Look.glass
    private val dark = Look.dark

    init {
        border.strokeWidth = 1f
        shine.strokeWidth = 2f
        border.color = if (dark) 0x29FFFFFF else 0x14000000
        shine.color = if (dark) 0x38FFFFFF else 0xE6FFFFFF.toInt()
        solid.color = if (tint != 0) tint else Look.cardSolid
    }

    override fun onBoundsChange(b: Rect) {
        rect.set(b)
        path.reset()
        path.addRoundRect(rect, radii, Path.Direction.CW)
        borderPath.reset()
        borderPath.addRoundRect(RectF(rect).apply { inset(0.5f, 0.5f) }, radii, Path.Direction.CW)
        if (!glass) return
        // Línea del degradado de CSS a 155°: dirección (sen θ, −cos θ) con el eje y hacia abajo.
        val a = Math.toRadians(155.0)
        val dx = sin(a).toFloat(); val dy = (-cos(a)).toFloat()
        val half = (abs(b.width() * dx) + abs(b.height() * dy)) / 2f
        val cx = rect.centerX(); val cy = rect.centerY()
        val colors = if (dark) intArrayOf(0x26FFFFFF, 0x0DFFFFFF, 0x17FFFFFF) else intArrayOf(0x08000000, 0x0C000000, 0x0F000000)
        fill.shader = LinearGradient(cx - dx * half, cy - dy * half, cx + dx * half, cy + dy * half, colors, floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
    }

    override fun draw(c: Canvas) {
        if (!glass) {
            c.drawPath(path, solid)
            return
        }
        if (tint != 0) c.drawPath(path, solid)
        c.drawPath(path, fill)
        // Brillo arriba: el borde, recortado a la franja superior.
        val save = c.save()
        c.clipPath(path)
        c.clipRect(rect.left, rect.top, rect.right, rect.top + radii[0].coerceAtLeast(2f))
        c.drawPath(path, shine)
        c.restoreToCount(save)
        c.drawPath(borderPath, border)
    }

    override fun getOutline(outline: Outline) {
        val b = bounds
        if (radii.all { it == radii[0] }) outline.setRoundRect(b, radii[0])
        else if (Build.VERSION.SDK_INT >= 30) outline.setPath(path)
        else @Suppress("DEPRECATION") outline.setConvexPath(path)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
