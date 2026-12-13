package com.imanol.studio.core

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

class HttpError(val code: Int) : IOException("HTTP $code")

/** Peticiones GET sencillas con HttpURLConnection (sin librerías). */
object Net {
    fun get(url: String, timeoutMs: Int = 12_000): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.setRequestProperty("User-Agent", "Studio/1.0 (Android)")
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("Accept-Encoding", "gzip")
            val code = c.responseCode
            if (code !in 200..299) throw HttpError(code)
            val raw = c.inputStream
            val input = if ("gzip".equals(c.contentEncoding, true)) GZIPInputStream(raw) else raw
            return input.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    fun bytes(url: String, timeoutMs: Int = 12_000): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.setRequestProperty("User-Agent", "Studio/1.0 (Android)")
            if (c.responseCode !in 200..299) throw HttpError(c.responseCode)
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }
}
