package com.imanol.studio.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import com.imanol.studio.core.Net
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Carga de imágenes propia: miniaturas reducidas al tamaño de la vista, caché en memoria y en disco.
 * Con «Modo ahorro» no se llama nunca.
 */
object Images {
    private val pool = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private val mem = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 16).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private var dir: File? = null

    fun init(ctx: Context) {
        dir = File(ctx.cacheDir, "img").apply { mkdirs() }
    }

    private fun name(url: String): String =
        MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Pone la imagen de url en v, a un ancho máximo de maxPx. */
    fun load(v: ImageView, url: String, maxPx: Int, alpha: Boolean = false) {
        v.tag = url
        mem.get(url)?.let { v.setImageBitmap(it); return }
        v.setImageDrawable(null)
        pool.execute {
            val bmp = runCatching {
                val f = dir?.let { File(it, name(url)) }
                val bytes = if (f != null && f.exists()) f.readBytes() else Net.bytes(url).also { b -> f?.writeBytes(b) }
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                var sample = 1
                while (o.outWidth / (sample * 2) >= maxPx) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = if (alpha) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565 })
            }.getOrNull() ?: return@execute
            mem.put(url, bmp)
            main.post { if (v.tag == url) v.setImageBitmap(bmp) }
        }
    }

    /** Borra del disco las imágenes de más de 7 días. */
    fun trim() = pool.execute {
        val limit = System.currentTimeMillis() - 7 * 86_400_000L
        dir?.listFiles()?.forEach { if (it.lastModified() < limit) it.delete() }
    }
}
