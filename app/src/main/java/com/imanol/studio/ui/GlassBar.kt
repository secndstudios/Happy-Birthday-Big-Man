package com.imanol.studio.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import androidx.annotation.RequiresApi

/**
 * Barra flotante de cristal (cabecera y barra de pestañas).
 *
 * Android 12 o más: desenfoque real. En cada fotograma se graba el contenido que hay debajo en un
 * RenderNode con RenderEffect (desenfoque de 22 dp y algo más de saturación). Es trabajo de la GPU:
 * no se copia la pantalla a un bitmap.
 * Android 8 a 11: «cristal ligero», con el mismo degradado y bordes, sin desenfoque.
 */
open class GlassBar @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : FrameLayout(ctx, attrs) {

    /** La vista que queda debajo (el contenido que se desplaza). */
    var source: View? = null
    protected var radii = FloatArray(8)
    private var glassBg: GlassDrawable? = null
    private val clip = Path()
    private var node: RenderNode? = null

    private val preDraw = ViewTreeObserver.OnPreDrawListener {
        if (Look.blurReal && source != null) invalidate()
        true
    }

    init { setWillNotDraw(false) }

    protected open fun tintColor(): Int = Look.barTint

    fun setCorners(r: FloatArray) { radii = r; restyle() }

    fun restyle() {
        glassBg = GlassDrawable(radii, tintColor()).also { it.setBounds(0, 0, width, height) }
        updateClip()
        invalidate()
    }

    private fun updateClip() {
        clip.reset()
        clip.addRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radii, Path.Direction.CW)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        glassBg?.setBounds(0, 0, w, h)
        updateClip()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(preDraw)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(preDraw)
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val save = c.save()
        c.clipPath(clip)
        if (Build.VERSION.SDK_INT >= 31 && Look.blurReal && c.isHardwareAccelerated) drawBackdrop(c)
        glassBg?.draw(c)
        c.restoreToCount(save)
    }

    @RequiresApi(31)
    private fun drawBackdrop(c: Canvas) {
        val src = source ?: return
        if (src.width == 0 || width == 0) return
        val radius = dpf(22f)
        val m = (radius * 2).toInt()
        val n = node ?: RenderNode("glass").also {
            val sat = ColorMatrix().apply { setSaturation(1.8f) }
            it.setRenderEffect(
                RenderEffect.createChainEffect(
                    RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP),
                    RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(sat)),
                )
            )
            node = it
        }
        val w = width + 2 * m
        val h = height + 2 * m
        n.setPosition(0, 0, w, h)
        val rc = n.beginRecording(w, h)
        rc.drawColor(Look.bg)
        rc.translate(m + src.x - x, m + src.y - y)
        src.draw(rc)
        n.endRecording()
        c.save()
        c.translate(-m.toFloat(), -m.toFloat())
        c.drawRenderNode(n)
        c.restore()
    }
}
