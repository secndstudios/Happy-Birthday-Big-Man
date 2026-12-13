package com.imanol.studio.ui

import android.animation.ObjectAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.imanol.studio.R

/** Cabecera flotante: primero la cinta de bolsa (36 dp) y debajo logotipo, título, lupa y rueda. */
class Header @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : GlassBar(ctx, attrs) {
    val ticker: TickerView
    private val titleView: TextView
    private val column: LinearLayout
    private val logo: ImageView
    private val backButton: ImageView
    var onSearch: (() -> Unit)? = null
    var onSettings: (() -> Unit)? = null
    var onBack: (() -> Unit)? = null

    init {
        column = ctx.vbox()
        ticker = TickerView(ctx)
        column.add(ticker, MATCH, dp(36))
        val row = ctx.hbox(8).pad(16, 8, 10, 8)
        logo = ImageView(ctx).apply {
            setImageResource(R.drawable.logo)
            contentDescription = "Studio"
        }
        row.add(logo, dp(34), dp(34))
        backButton = ctx.iconButton(R.drawable.ic_back, "Volver") { onBack?.invoke() }
        backButton.visibility = GONE
        row.add(backButton, dp(48), dp(48))
        titleView = ctx.title("Studio", 1.3f).apply { maxLines = 1 }
        titleView.accessibilityHeading()
        row.add(titleView, 0, WRAP, 1f)
        row.add(ctx.iconButton(R.drawable.ic_search, "Buscar") { onSearch?.invoke() }, dp(48), dp(48))
        row.add(ctx.iconButton(R.drawable.ic_settings, "Ajustes") { onSettings?.invoke() }, dp(48), dp(48))
        column.add(row)
        addView(column, LayoutParams(MATCH, WRAP))
        val r = dpf(22f)
        setCorners(floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r))
    }

    fun setTitle(s: String) { titleView.text = s }

    /** En las pantallas de segundo nivel, el logotipo deja sitio a una flecha de «Volver». */
    fun showBack(show: Boolean) {
        backButton.visibility = if (show) VISIBLE else GONE
        logo.visibility = if (show) GONE else VISIBLE
        (column.getChildAt(1) as LinearLayout).setPadding(dp(if (show) 4 else 16), dp(8), dp(10), dp(8))
    }

    fun showTicker(show: Boolean) { ticker.visibility = if (show) View.VISIBLE else View.GONE }

    fun setTopInset(px: Int) { setPadding(0, px, 0, 0) }
}

/** Barra de pestañas flotante en forma de píldora; la selección se desliza de un icono a otro. */
class TabBar @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : GlassBar(ctx, attrs) {
    class Tab(val label: String, val icon: Int)

    val tabs = listOf(
        Tab("Inicio", R.drawable.ic_tab_inicio),
        Tab("Deportes", R.drawable.ic_tab_deportes),
        Tab("Vídeos", R.drawable.ic_tab_videos),
        Tab("Economía", R.drawable.ic_tab_economia),
        Tab("Más", R.drawable.ic_tab_mas),
    )
    var onPick: ((Int) -> Unit)? = null
    private val pill = View(ctx)
    private val row = ctx.hbox(2)
    private val cells = ArrayList<LinearLayout>()
    private val icons = ArrayList<ImageView>()
    private val labels = ArrayList<TextView>()
    var selected = 0; private set

    init {
        setPadding(dp(6), dp(6), dp(6), dp(6))
        addView(pill, LayoutParams(0, 0))
        tabs.forEachIndexed { i, t ->
            val cell = ctx.vbox(2).apply {
                gravity = Gravity.CENTER
                minimumHeight = dp(56)
            }
            val ic = ctx.icon(t.icon, 28)
            cell.add(ic, dp(28), dp(28))
            val lb = ctx.text(t.label, 0.6f, Weight.MEDIUM, lines = 1).apply { gravity = Gravity.CENTER; visibility = GONE }
            cell.add(lb, WRAP, WRAP)
            (ic.layoutParams as LinearLayout.LayoutParams).gravity = Gravity.CENTER_HORIZONTAL
            cell.onTap(t.label) { onPick?.invoke(i) }
            cells += cell; icons += ic; labels += lb
            row.add(cell, 0, WRAP, 1f)
        }
        addView(row, LayoutParams(MATCH, WRAP))
        pill.background = rounded(Look.navPill, 28)
        pill.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        val r = dpf(34f)
        setCorners(FloatArray(8) { r })
        select(0, false)
    }

    override fun tintColor(): Int = Look.navTint

    fun showLabels(show: Boolean) = labels.forEach { it.visibility = if (show) VISIBLE else GONE }

    fun select(i: Int, animate: Boolean) {
        val changed = i != selected
        selected = i
        icons.forEachIndexed { k, v -> v.imageTintList = android.content.res.ColorStateList.valueOf(if (k == i) Look.ink else Look.muted) }
        labels.forEachIndexed { k, v -> v.setTextColor(if (k == i) Look.ink else Look.muted) }
        cells.forEachIndexed { k, v -> v.isSelected = k == i }
        placePill(animate && changed && Look.anim)
    }

    private fun placePill(animate: Boolean) {
        if (cells.isEmpty() || cells[0].width == 0) return
        val target = (cells[selected].left - cells[0].left).toFloat()
        if (animate) ObjectAnimator.ofFloat(pill, "translationX", pill.translationX, target).apply {
            duration = 400
            interpolator = PathInterpolator(0.3f, 1.25f, 0.4f, 1f)
            start()
        } else pill.translationX = target
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        val c0 = cells[0]
        val left = paddingLeft + c0.left
        val top = paddingTop + c0.top
        pill.layout(left, top, left + c0.width, top + row.height)
        placePill(false)
    }
}

fun View.accessibilityHeading() {
    if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
}
