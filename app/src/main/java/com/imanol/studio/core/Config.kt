package com.imanol.studio.core

/** Direcciones del servidor. La app nunca lleva claves: solo habla con estas dos direcciones. */
object Config {
    /** news.json que genera GitHub Actions y publica GitHub Pages. */
    const val NEWS_URL = "https://secndstudios.github.io/Happy-Birthday-Big-Man/news.json"

    /** Cloudflare Worker con caché (marcadores, plantillas, bolsa y YouTube). */
    const val API_URL = "https://studio-api.WORKERS_SUBDOMAIN.workers.dev"
}
