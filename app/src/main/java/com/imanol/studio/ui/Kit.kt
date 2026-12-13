package com.imanol.studio.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Piezas pequeñas para montar las pantallas con vistas clásicas, sin inflar XML en cada fila. */

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

enum class Weight { REGULAR, MEDIUM, BOLD }

fun Context.text(
    s: CharSequence,
    em: Float = 1f,
    w: Weight = Weight.REGULAR,
    color: Int = Look.ink,
    mono: Boolean = false,
    lines: Int = 0,
    fit: Boolean = false,
): TextView = (if (fit) FitText(this) else TextView(this)).apply {
    text = s
    setTextSize(TypedValue.COMPLEX_UNIT_SP, Look.base * em)
    typeface = if (mono) Look.mono else when (w) {
        Weight.REGULAR -> Look.regular
        Weight.MEDIUM -> Look.medium
        Weight.BOLD -> Look.bold
    }
    setTextColor(color)
    if (mono) letterSpacing = -0.05f
    includeFontPadding = false
    setLineSpacing(0f, if (mono) 1.05f else 1.22f)
    if (lines > 0) {
        maxLines = lines
        ellipsize = TextUtils.TruncateAt.END
    }
}

/** Títulos: JetBrains Mono Bold con −0,05 em. */
fun Context.title(s: CharSequence, em: Float = 1.25f, color: Int = Look.ink): TextView =
    text(s, em, Weight.BOLD, color, mono = true)

fun Context.vbox(gapDp: Int = 0): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    if (gapDp > 0) gap(gapDp)
}

fun Context.hbox(gapDp: Int = 0): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    if (gapDp > 0) gap(gapDp)
}

fun LinearLayout.gap(gapDp: Int) {
    dividerDrawable = Gap(dp(gapDp))
    showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
}

private class Gap(private val px: Int) : Drawable() {
    override fun getIntrinsicWidth() = px
    override fun getIntrinsicHeight() = px
    override fun draw(canvas: Canvas) {}
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSPARENT
}

fun <T : View> LinearLayout.add(v: T, w: Int = MATCH, h: Int = WRAP, weight: Float = 0f): T {
    addView(v, LinearLayout.LayoutParams(w, h, weight))
    return v
}

fun <T : View> T.pad(l: Int, t: Int = l, r: Int = l, b: Int = t): T {
    setPadding(dp(l), dp(t), dp(r), dp(b)); return this
}

/** Tarjeta de cristal (16 dp) o lisa, según Ajustes. */
fun Context.card(radiusDp: Int = 16): LinearLayout = vbox().apply {
    background = GlassDrawable(dpf(radiusDp.toFloat()))
    clipToOutline = true
}

fun Context.line(): View = View(this).apply {
    setBackgroundColor(Look.line)
    layoutParams = LinearLayout.LayoutParams(MATCH, 1)
}

fun rounded(color: Int, radiusDp: Int, strokeColor: Int = 0, strokeDp: Int = 0): GradientDrawable = GradientDrawable().apply {
    setColor(color)
    cornerRadius = dpf(radiusDp.toFloat())
    if (strokeDp > 0) setStroke(dp(strokeDp), strokeColor)
}

// ---------- Toque: escala 0,96 al pulsar y rol de botón para TalkBack ----------

@SuppressLint("ClickableViewAccessibility")
private object Press : View.OnTouchListener {
    override fun onTouch(v: View, e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN ->
                if (Look.anim) v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(110).start() else v.alpha = 0.6f
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                if (Look.anim) v.animate().scaleX(1f).scaleY(1f).setDuration(160).start() else v.alpha = 1f
        }
        return false
    }
}

class Role(private val cls: String, private val checked: Boolean? = null) : View.AccessibilityDelegate() {
    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(host, info)
        info.className = cls
        if (checked != null) {
            info.isCheckable = true
            if (android.os.Build.VERSION.SDK_INT >= 36) {
                info.checked = if (checked) AccessibilityNodeInfo.CHECKED_STATE_TRUE else AccessibilityNodeInfo.CHECKED_STATE_FALSE
            } else {
                @Suppress("DEPRECATION")
                info.isChecked = checked
            }
        }
    }
}

fun View.onTap(description: CharSequence? = null, action: () -> Unit): View {
    isClickable = true
    isFocusable = true
    setOnClickListener { action() }
    setOnTouchListener(Press)
    if (description != null) contentDescription = description
    if (accessibilityDelegate == null) accessibilityDelegate = Role(Button::class.java.name)
    return this
}

// ---------- Botones ----------

enum class Btn { PRIMARY, OUTLINE, FILLED_OUTLINE, GHOST, GLASS }

fun Context.button(label: String, style: Btn = Btn.PRIMARY, em: Float = 0.95f, heightDp: Int = 56, icon: Int = 0, action: () -> Unit): TextView =
    text(label, em, Weight.BOLD).apply {
        gravity = Gravity.CENTER
        minHeight = dp(heightDp)
        minWidth = dp(48)
        pad(14, 6)
        when (style) {
            Btn.PRIMARY -> { background = rounded(Look.ink, 14); setTextColor(Look.bg) }
            Btn.OUTLINE -> { background = rounded(0, 14, Look.ink, 2); setTextColor(Look.ink) }
            Btn.FILLED_OUTLINE -> { background = rounded(Look.ink, 14, Look.ink, 2); setTextColor(Look.bg) }
            Btn.GHOST -> { background = null; setTextColor(Look.ink) }
            Btn.GLASS -> { background = GlassDrawable(dpf(14f)); setTextColor(Look.ink) }
        }
        if (icon != 0) {
            val d = context.getDrawable(icon)!!.mutate()
            val s = dp(20)
            d.setBounds(0, 0, s, s)
            setCompoundDrawables(d, null, null, null)
            compoundDrawablePadding = dp(8)
            compoundDrawableTintList = ColorStateList.valueOf(currentTextColor)
        }
        onTap(action = action)
    }

/** Filtro en forma de píldora: el elegido va relleno. */
fun Context.chip(label: String, on: Boolean, action: () -> Unit): TextView =
    text(label, 0.85f, Weight.BOLD, if (on) Look.bg else Look.ink).apply {
        gravity = Gravity.CENTER
        minHeight = dp(48)
        pad(16, 0)
        background = if (on) rounded(Look.ink, 24, Look.ink, 2) else rounded(Look.chipBg, 24, Look.line, 2)
        accessibilityDelegate = Role(Button::class.java.name, on)
        onTap(action = action)
    }

fun Context.chipRow(items: List<Triple<String, Boolean, () -> Unit>>): HorizontalScrollView =
    HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        clipToPadding = false
        overScrollMode = View.OVER_SCROLL_NEVER
        val row = hbox(8)
        items.forEach { (l, on, a) -> row.add(chip(l, on, a), WRAP, WRAP) }
        addView(row)
    }

/** Selector de opciones del mismo ancho (Ajustes, periodo de la gráfica…). */
fun Context.segmented(labels: List<String>, selected: Int, heightDp: Int = 56, radiusDp: Int = 12, pick: (Int) -> Unit): LinearLayout =
    hbox(8).apply {
        labels.forEachIndexed { i, l ->
            val on = i == selected
            val b = text(l, 0.8f, Weight.BOLD, if (on) Look.bg else Look.ink, fit = true).apply {
                gravity = Gravity.CENTER
                minHeight = dp(heightDp)
                pad(6, 4)
                background = if (on) rounded(Look.ink, radiusDp, Look.ink, 2) else rounded(Look.chipBg, radiusDp, Look.line, 2)
                accessibilityDelegate = Role(Button::class.java.name, on)
                onTap { pick(i) }
            }
            add(b, 0, WRAP, 1f)
        }
    }

/** Fila con interruptor: toda la fila se toca y TalkBack la lee como interruptor. */
fun Context.switchRow(label: String, sub: String?, checked: Boolean, toggle: (Boolean) -> Unit): LinearLayout =
    hbox(12).apply {
        background = GlassDrawable(dpf(14f))
        minimumHeight = dp(64)
        pad(14, 10)
        val texts = vbox(2)
        texts.add(text(label, 0.95f, Weight.MEDIUM))
        if (!sub.isNullOrEmpty()) texts.add(text(sub, 0.7f, color = Look.muted))
        add(texts, 0, WRAP, 1f)
        val sw = SwitchView(context).apply { setChecked(checked, false) }
        add(sw, dp(56), dp(32))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        sw.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        contentDescription = if (sub.isNullOrEmpty()) label else "$label. $sub"
        var state = checked
        accessibilityDelegate = Role(android.widget.Switch::class.java.name, state)
        onTap {
            state = !state
            sw.setChecked(state, true)
            accessibilityDelegate = Role(android.widget.Switch::class.java.name, state)
            toggle(state)
        }
    }

/** Avatar redondo con iniciales (o foto cuando la fuente la dé, a partir de la fase 5). */
fun Context.avatar(name: String, sizeDp: Int = 44, em: Float = 0.75f): TextView =
    text(com.imanol.studio.core.Fmt.initials(name), em, Weight.BOLD, mono = true).apply {
        gravity = Gravity.CENTER
        background = rounded(Look.avatarBg, sizeDp / 2)
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

fun Context.icon(res: Int, sizeDp: Int = 26, color: Int = Look.ink): ImageView = ImageView(this).apply {
    setImageResource(res)
    imageTintList = ColorStateList.valueOf(color)
    scaleType = ImageView.ScaleType.CENTER_INSIDE
    layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
}

/** Botón de icono de 48 dp con su descripción para TalkBack. */
fun Context.iconButton(res: Int, description: String, action: () -> Unit): ImageView = icon(res, 48).apply {
    setPadding(dp(11), dp(11), dp(11), dp(11))
    onTap(description, action)
}

/** Pastilla verde o roja con el cambio de un valor. */
fun Context.changePill(textValue: String, change: Double): TextView =
    text(textValue, 0.75f, Weight.BOLD, 0xFFFFFFFF.toInt()).apply {
        gravity = Gravity.END
        background = rounded(Look.changeColor(change), 8)
        pad(8, 3)
        minWidth = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, Look.base * 0.75f * 4.6f, resources.displayMetrics).toInt()
    }

/** Cabecera de una tarjeta: título en mono y, a la derecha, una nota o un botón. */
fun Context.cardHeader(titleText: String, right: View? = null): LinearLayout = hbox(8).apply {
    pad(14, 12, if (right is TextView && right.isClickable) 6 else 14, 6)
    // El título nunca se aprieta; la nota de la derecha usa el sitio que quede.
    add(title(titleText).apply { maxLines = 1 }, WRAP, WRAP)
    if (right != null) {
        if (right is TextView && !right.isClickable) {
            right.gravity = Gravity.END
            add(right, 0, WRAP, 1f)
        } else {
            add(View(context), 0, 1, 1f)
            add(right, WRAP, WRAP)
        }
    }
}

/** Enlace de texto pequeño en negrita, de al menos 48 dp de alto. */
fun Context.link(label: String, action: () -> Unit): TextView = text(label, 0.8f, Weight.BOLD).apply {
    gravity = Gravity.CENTER
    minHeight = dp(48)
    pad(10, 0)
    onTap(action = action)
}

/** Nota pequeña en gris. */
fun Context.note(s: String, em: Float = 0.75f): TextView = text(s, em, color = Look.muted)

/** Entrada de las filas: aparecen deslizándose 8 dp desde la izquierda. */
object Enter {
    var fresh = false

    fun row(v: View, index: Int) {
        if (!fresh || !Look.anim || index > 10) return
        v.alpha = 0f
        v.translationX = -dpf(8f)
        v.animate().alpha(1f).translationX(0f).setStartDelay(index * 30L).setDuration(350).start()
    }
}
