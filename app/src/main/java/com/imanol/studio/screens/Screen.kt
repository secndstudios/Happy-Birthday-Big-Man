package com.imanol.studio.screens

import com.imanol.studio.core.Prefs
import com.imanol.studio.data.Repo
import com.imanol.studio.ui.Row

/** Lo que una pantalla puede pedirle a la Activity. */
interface Host {
    val prefs: Prefs
    val repo: Repo
    fun go(route: Route)
    /** Cambia la pantalla actual por otra sin apilarla (valor anterior / siguiente). */
    fun replace(route: Route)
    fun tab(index: Int)
    fun back()
    /** Vuelve a pintar la pantalla actual (tras guardar, fijar, filtrar…). */
    fun refresh()
    /** Abre una noticia como ventana emergente de cristal, sin cambiar de pantalla. */
    fun showNews(id: String)
    fun say(message: String)
    fun openUrl(url: String)
    /** Reproduce el vídeo dentro de la app, en una ventana emergente de cristal. */
    fun openVideo(video: com.imanol.studio.data.Video)
    fun share(title: String, link: String)
    /** Ajustes que cambian el aspecto de toda la app. */
    fun restyle(recreate: Boolean)
}

/** Dirección de una pantalla. Se guarda como texto para sobrevivir a un cambio de tema. */
data class Route(val name: String, val arg: String = "") {
    fun encode() = "$name|$arg"

    companion object {
        fun decode(s: String) = s.split('|', limit = 2).let { Route(it[0], it.getOrElse(1) { "" }) }

        // Pestañas
        const val INICIO = "inicio"
        const val DEPORTES = "deportes"
        const val VIDEOS = "videos"
        const val ECONOMIA = "economia"
        const val MAS = "mas"
        val TABS = listOf(INICIO, DEPORTES, VIDEOS, ECONOMIA, MAS)

        // Otras pantallas
        const val MARCADOR = "marcador"
        const val PARTIDOS = "partidos"
        const val VALOR = "valor"
        const val MI_BOLSA = "mibolsa"
        const val CANALES = "canales"
        const val JUGADORES = "jugadores"
        const val JUGADOR = "jugador"
        const val BUSCAR = "buscar"
        const val GUARDADOS = "guardados"
        const val LECTOR = "lector"
        const val AJUSTES = "ajustes"
        const val FUENTES = "fuentes"
    }
}

abstract class Screen(protected val host: Host) {
    abstract val title: String
    /** Pestaña que se marca abajo mientras se ve esta pantalla. */
    abstract val tab: Int
    /** Hueco entre la cabecera y la primera fila. */
    open val topGapDp: Int = 16
    abstract fun rows(): List<Row>
    open fun onShow() {}
    open fun onHide() {}

    protected val prefs get() = host.prefs
    protected val repo get() = host.repo
}
