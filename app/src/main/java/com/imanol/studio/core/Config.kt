package com.imanol.studio.core

/** Direcciones del servidor. La app nunca lleva claves: solo habla con estas dos direcciones. */
object Config {
    /** GitHub Pages: news.json y la copia de los datos que genera GitHub Actions cada 5 minutos. */
    const val PAGES_URL = "https://secndstudios.github.io/Happy-Birthday-Big-Man"
    const val NEWS_URL = "$PAGES_URL/news.json"

    /** Cloudflare Worker con caché (marcadores, plantillas, bolsa y YouTube). */
    const val API_URL = "https://studio-api.unmasked756.workers.dev"
}
