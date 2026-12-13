package com.imanol.studio.ui

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView

/**
 * Una fila de la lista de una pantalla. Las filas del mismo «kind» comparten vista y se reciclan.
 * Si version no es null y no cambia, la fila no se vuelve a pintar.
 */
class Row(
    val key: String,
    val kind: String,
    val version: Any? = null,
    val gapDp: Int = 12,
    val bleed: Boolean = false,
    val enter: Boolean = false,
    val make: (Context) -> View,
    val bind: (View) -> Unit = {},
)

/** Bloque único (una tarjeta, una cabecera…): se monta entero cada vez que se pinta. */
fun block(key: String, gapDp: Int = 12, bleed: Boolean = false, version: Any? = null, build: (Context) -> View) = Row(
    key = key, kind = "block:$key", version = version, gapDp = gapDp, bleed = bleed,
    make = { FrameLayout(it) },
    bind = { v ->
        val f = v as FrameLayout
        f.removeAllViews()
        f.addView(build(f.context), FrameLayout.LayoutParams(MATCH, WRAP))
    },
)

class RowsAdapter : RecyclerView.Adapter<RowsAdapter.VH>() {
    class VH(v: View) : RecyclerView.ViewHolder(v)

    private val kinds = HashMap<String, Int>()
    private val makers = ArrayList<(Context) -> View>()
    var rows: List<Row> = emptyList(); private set

    fun submit(next: List<Row>) {
        next.forEach { r -> if (r.kind !in kinds) { kinds[r.kind] = makers.size; makers += r.make } }
        val old = rows
        rows = next
        DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = old.size
            override fun getNewListSize() = next.size
            override fun areItemsTheSame(o: Int, n: Int) = old[o].key == next[n].key && old[o].kind == next[n].kind
            override fun areContentsTheSame(o: Int, n: Int) = old[o].version != null && old[o].version == next[n].version
        }, false).dispatchUpdatesTo(this)
    }

    override fun getItemCount() = rows.size
    override fun getItemViewType(position: Int) = kinds.getValue(rows[position].kind)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(makers[viewType](parent.context).apply { layoutParams = RecyclerView.LayoutParams(MATCH, WRAP) })

    override fun onBindViewHolder(holder: VH, position: Int) {
        val r = rows[position]
        r.bind(holder.itemView)
        if (r.enter) Enter.row(holder.itemView, position)
    }
}

/** Márgenes de 16 dp a los lados y el hueco entre filas. */
class RowsSpacing(private val adapter: RowsAdapter) : RecyclerView.ItemDecoration() {
    override fun getItemOffsets(out: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        val pos = parent.getChildAdapterPosition(view)
        if (pos == RecyclerView.NO_POSITION || pos >= adapter.rows.size) return
        val r = adapter.rows[pos]
        val side = if (r.bleed) 0 else dp(16)
        out.set(side, if (pos == 0) 0 else dp(r.gapDp), side, 0)
    }
}
