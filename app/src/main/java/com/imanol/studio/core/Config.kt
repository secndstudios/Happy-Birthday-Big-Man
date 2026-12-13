package com.imanol.studio.core

/** Direcciones del servidor. La app nunca lleva claves: solo habla con estas dos direcciones. */
object Config {
    /** GitHub Pages: news.json y la copia de los datos que genera GitHub Actions cada 5 minutos. */
    const val PAGES_URL = "https://secndstudios.github.io/Happy-Birthday-Big-Man"
    const val NEWS_URL = "$PAGES_URL/news.json"

    /**
     * Servidores con el mismo código (marcadores, plantillas, bolsa y YouTube), por orden.
     * Si las operadoras bloquean uno durante los partidos de LaLiga, se usa el siguiente;
     * y si no responde ninguno, la copia de GitHub Pages.
     */
    val API_URLS = listOf(
        "https://studio-api.unmasked756.workers.dev",
        "https://DENO_DEPLOY_URL", // TODO: dirección de Deno Deploy cuando Imanol cree el proyecto.
    ).filter { !it.contains("DENO_DEPLOY_URL") }
}
