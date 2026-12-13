package com.imanol.studio.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Typeface
import android.os.Build
import com.imanol.studio.R
import com.imanol.studio.core.Prefs

/**
 * Estado visual de toda la app: tema, letra, cristal y animaciones.
 * Solo blanco, negro y grises; el único color es el verde y el rojo de la bolsa.
 */
object Look {
    var dark = true; private set
    var glass = true; private set
    var anim = true; private set
    /** Tamaño de letra base en sp: 20, 23 o 26. */
    var base = 20f; private set
    var density = 1f; private set

    lateinit var regular: Typeface; private set
    lateinit var medium: Typeface; private set
    lateinit var bold: Typeface; private set
    lateinit var mono: Typeface; private set

    val SIZES = floatArrayOf(20f, 23f, 26f)

    fun load(ctx: Context, prefs: Prefs) {
        dark = prefs.dark
        glass = prefs.on("glass")
        // Se apagan con el ajuste de la app o si el sistema tiene las animaciones desactivadas.
        anim = prefs.on("anim") && ValueAnimator.areAnimatorsEnabled()
        base = SIZES[prefs.size]
        density = ctx.resources.displayMetrics.density
        if (!::regular.isInitialized) {
            val r = ctx.resources
            regular = r.getFont(R.font.inter_regular)
            medium = r.getFont(R.font.inter_medium)
            bold = r.getFont(R.font.inter_bold)
            mono = r.getFont(R.font.jetbrains_mono_bold)
        }
    }

    /** Desenfoque real solo en Android 12 o más; en 8 a 11, cristal ligero. */
    val blurReal: Boolean get() = glass && Build.VERSION.SDK_INT >= 31

    val bg get() = if (dark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    val ink get() = if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    val muted get() = if (dark) 0xFF8E8E93.toInt() else 0xFF6E6E73.toInt()
    val line get() = if (dark) 0x1AFFFFFF else 0x14000000
    val cardSolid get() = if (dark) 0xFF1C1C1E.toInt() else 0xFFF2F2F7.toInt()
    val up get() = if (dark) 0xFF30D158.toInt() else 0xFF00A63E.toInt()
    val down get() = if (dark) 0xFFFF453A.toInt() else 0xFFE5251B.toInt()
    val avatarBg get() = if (dark) 0xFF2C2C2E.toInt() else 0xFFE5E5EA.toInt()
    val chipBg get() = if (!glass) cardSolid else if (dark) 0x1AFFFFFF else 0x0A000000
    val switchOff get() = if (dark) 0x2EFFFFFF else 0x26000000
    val navPill get() = if (dark) 0x29FFFFFF else 0x14000000

    /**
     * Fondo de la cabecera. Con desenfoque real es translúcido; en Android 8 a 11 («cristal ligero»)
     * es opaco, con el mismo degradado y bordes encima, para que no se transparente el texto de debajo.
     */
    val barTint get() = when {
        blurReal -> if (dark) 0x8C000000.toInt() else 0xA6FFFFFF.toInt()
        else -> bg
    }
    val navTint get() = when {
        !glass -> cardSolid
        blurReal -> if (dark) 0x8C1C1C1E.toInt() else 0xB3FFFFFF.toInt()
        else -> if (dark) 0xFF111113.toInt() else 0xFFF7F7F9.toInt()
    }
    val toastBg get() = when {
        blurReal -> if (dark) 0xBF2C2C2E.toInt() else 0xD9FFFFFF.toInt()
        else -> if (dark) 0xFF2C2C2E.toInt() else 0xFFF2F2F7.toInt()
    }

    fun changeColor(v: Double) = if (v >= 0) up else down
}

fun dp(v: Int): Int = (v * Look.density + 0.5f).toInt()
fun dpf(v: Float): Float = v * Look.density
