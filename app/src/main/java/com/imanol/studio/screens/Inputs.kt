package com.imanol.studio.screens

import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import com.imanol.studio.ui.Look
import com.imanol.studio.ui.Row
import com.imanol.studio.ui.dp
import com.imanol.studio.ui.rounded

/** Caja de búsqueda. Su fila no se vuelve a pintar al escribir, para no perder el foco. */
fun searchInput(key: String, hint: String, description: String, onChange: (String) -> Unit): Row = Row(
    key = key, kind = "input:$key", version = "fija", gapDp = 8,
    make = { ctx -> ctx.searchField(hint, description, onChange) },
)

private fun Context.searchField(hint: String, description: String, onChange: (String) -> Unit): EditText = EditText(this).apply {
    this.hint = hint
    contentDescription = description
    setTextSize(TypedValue.COMPLEX_UNIT_SP, Look.base)
    typeface = Look.regular
    setTextColor(Look.ink)
    setHintTextColor(Look.muted)
    background = rounded(Look.chipBg, 14, Look.ink, 2)
    minHeight = dp(56)
    setPadding(dp(14), dp(10), dp(14), dp(10))
    isSingleLine = true
    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    imeOptions = EditorInfo.IME_ACTION_SEARCH
    if (android.os.Build.VERSION.SDK_INT >= 29) textCursorDrawable = rounded(Look.ink, 1).apply { setSize(dp(2), 0) }
    setOnEditorActionListener { v, _, _ ->
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(v.windowToken, 0)
        true
    }
    addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(s: Editable?) = onChange(s?.toString() ?: "")
    })
}
