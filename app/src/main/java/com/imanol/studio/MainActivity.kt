package com.imanol.studio

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.imanol.studio.core.Fmt
import com.imanol.studio.screens.ChannelsScreen
import com.imanol.studio.screens.EconomyScreen
import com.imanol.studio.screens.HomeScreen
import com.imanol.studio.screens.Host
import com.imanol.studio.screens.MatchesScreen
import com.imanol.studio.screens.MoreScreen
import com.imanol.studio.screens.PlayerScreen
import com.imanol.studio.screens.PlayersScreen
import com.imanol.studio.screens.PortfolioScreen
import com.imanol.studio.screens.QuoteScreen
import com.imanol.studio.screens.ReaderScreen
import com.imanol.studio.screens.Route
import com.imanol.studio.screens.SavedScreen
import com.imanol.studio.screens.ScoreScreen
import com.imanol.studio.screens.Screen
import com.imanol.studio.screens.SearchScreen
import com.imanol.studio.screens.SettingsScreen
import com.imanol.studio.screens.SportsScreen
import com.imanol.studio.screens.VideosScreen
import com.imanol.studio.screens.changeText
import com.imanol.studio.screens.pinnedQuotes
import com.imanol.studio.screens.spokenQuote
import com.imanol.studio.ui.Enter
import com.imanol.studio.ui.Header
import com.imanol.studio.ui.Look
import com.imanol.studio.ui.RowsAdapter
import com.imanol.studio.ui.RowsSpacing
import com.imanol.studio.ui.TabBar
import com.imanol.studio.ui.TickerView
import com.imanol.studio.ui.dp
import com.imanol.studio.ui.dpf
import com.imanol.studio.ui.WRAP
import com.imanol.studio.ui.add
import com.imanol.studio.ui.button
import com.imanol.studio.ui.hbox
import com.imanol.studio.ui.pad
import com.imanol.studio.ui.text
import com.imanol.studio.ui.title
import com.imanol.studio.ui.vbox
import com.imanol.studio.ui.accessibilityHeading

/** Una sola Activity. Las pantallas son listas que se cambian dentro de «content». */
class MainActivity : Activity(), Host {

    private class Entry(val route: Route, var state: Parcelable? = null)

    private val app get() = application as StudioApp
    override val prefs get() = app.prefs
    override val repo get() = app.repo

    private lateinit var root: FrameLayout
    private lateinit var content: FrameLayout
    private lateinit var header: Header
    private lateinit var tabBar: TabBar
    private lateinit var toast: TextView

    private val stack = ArrayList<Entry>()
    private var screen: Screen? = null
    private var list: RecyclerView? = null
    private var adapter: RowsAdapter? = null
    private var resumed = false

    private var userScrolled = false
    private var insetTop = 0
    private var insetBottom = 0
    private var ime = 0

    private val hideToast = Runnable {
        if (Look.anim) toast.animate().alpha(0f).setDuration(200).withEndAction { toast.visibility = View.GONE }.start()
        else toast.visibility = View.GONE
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Look.load(this, prefs)
        setTheme(if (Look.dark) R.style.Theme_Studio else R.style.Theme_Studio_Light)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        root = findViewById(R.id.root)
        content = findViewById(R.id.content)
        header = findViewById(R.id.header)
        tabBar = findViewById(R.id.tabbar)
        toast = findViewById(R.id.toast)

        root.setBackgroundColor(Look.bg)
        content.setBackgroundColor(Look.bg)
        edgeToEdge()

        header.source = content
        tabBar.source = content
        header.onSearch = { go(Route(Route.BUSCAR)) }
        header.onSettings = { go(Route(Route.AJUSTES)) }
        header.onBack = { back() }
        header.ticker.onPick = { id -> if (id.isEmpty()) tab(3) else go(Route(Route.VALOR, id)) }
        tabBar.onPick = { tab(it) }
        header.addOnLayoutChangeListener { _, _, t, _, b, _, ot, _, ob -> if (b - t != ob - ot) updatePadding() }
        tabBar.addOnLayoutChangeListener { _, _, t, _, b, _, ot, _, ob -> if (b - t != ob - ot) updatePadding() }

        toast.apply {
            setTextColor(Look.ink)
            textSize = Look.base * 0.9f
            typeface = Look.regular
            setLineSpacing(0f, 1.3f)
            background = com.imanol.studio.ui.GlassDrawable(dpf(14f), Look.toastBg)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        applyChrome()

        savedInstanceState?.getStringArrayList("stack")?.forEach { stack += Entry(Route.decode(it)) }
        if (stack.isEmpty()) stack += Entry(Route(Route.INICIO))
        // Solo en la versión de pruebas: abrir una pantalla concreta con
        // adb shell am start -n com.imanol.studio/.MainActivity --es ruta "valor|ibex"
        val debuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable && savedInstanceState == null) intent?.getStringExtra("ruta")?.let { r ->
            stack.clear()
            stack += Entry(Route(Route.INICIO))
            Route.decode(r).takeIf { it.name != Route.INICIO }?.let { stack += Entry(it) }
            if (Route.decode(r).name in Route.TABS) { stack.clear(); stack += Entry(Route.decode(r)) }
        }

        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { back() }
        }
        repo.onChange = { refresh(); updateTicker() }
        // Avisos: se preparan después del primer fotograma para no retrasar el arranque.
        root.postDelayed({
            if (Build.VERSION.SDK_INT >= 33 && !prefs.on("askedNotif") &&
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                prefs.set("askedNotif", true)
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
            }
            Thread { com.imanol.studio.alerts.Alerts.setup(applicationContext, prefs) }.start()
            com.imanol.studio.ui.Images.trim()
        }, 1500)
        show(animate = false)
    }

    /** Mientras la app está abierta, vuelve a pedir lo que caduque (cada 30 s mira; el Repo decide). */
    private val tick = object : Runnable {
        override fun run() {
            repo.refresh()
            root.postDelayed(this, 30_000)
        }
    }

    @Deprecated("Solo se usa por debajo de Android 13")
    @Suppress("DEPRECATION")
    override fun onBackPressed() = back()

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList("stack", ArrayList(stack.map { it.route.encode() }))
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        player?.onResume()
        screen?.onShow()
        root.removeCallbacks(tick)
        root.post(tick)
    }

    override fun onPause() {
        player?.onPause()
        resumed = false
        root.removeCallbacks(tick)
        screen?.onHide()
        super.onPause()
    }

    // ---------- Pantalla completa con la cabecera y la barra flotando encima ----------

    @Suppress("DEPRECATION")
    private fun edgeToEdge() {
        val light = !Look.dark
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (light) mask else 0, mask)
        } else {
            var flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            if (light) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            window.decorView.systemUiVisibility = flags
        }
        // Barra de navegación del sistema casi opaca: con los tres botones no se mezcla con el contenido.
        window.navigationBarColor = (Look.bg and 0x00FFFFFF) or 0xE6000000.toInt()
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        root.setOnApplyWindowInsetsListener { _, ins ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = ins.getInsets(WindowInsets.Type.systemBars())
                insetTop = bars.top; insetBottom = bars.bottom
                ime = ins.getInsets(WindowInsets.Type.ime()).bottom.let { if (it > insetBottom) it else 0 }
            } else {
                insetTop = ins.systemWindowInsetTop
                val b = ins.systemWindowInsetBottom
                ime = if (b > dp(120)) b else 0
                insetBottom = if (ime > 0) ins.stableInsetBottom else b
            }
            header.setTopInset(insetTop)
            (tabBar.layoutParams as FrameLayout.LayoutParams).bottomMargin = dp(14) + insetBottom
            tabBar.visibility = if (ime > 0) View.GONE else View.VISIBLE
            tabBar.requestLayout()
            updatePadding()
            ins
        }
    }

    private fun updatePadding() {
        val rv = list ?: return
        val s = screen ?: return
        val top = header.height + dp(s.topGapDp)
        val bottom = if (ime > 0) ime + dp(16) else tabBar.height + dp(14) + insetBottom + dp(24)
        if (rv.paddingTop != top || rv.paddingBottom != bottom) {
            // Si la lista aún no se ha movido, que siga arriba del todo con el nuevo hueco.
            val atTop = !rv.canScrollVertically(-1) || (rv.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition() == 0 && stack.last().state == null && !userScrolled
            rv.setPadding(0, top, 0, bottom)
            if (atTop) rv.scrollToPosition(0)
        }
        (toast.layoutParams as FrameLayout.LayoutParams).bottomMargin =
            if (ime > 0) ime + dp(12) else tabBar.height + dp(14) + insetBottom + dp(12)
        toast.requestLayout()
    }

    // ---------- Navegación ----------

    private fun make(r: Route): Screen = when (r.name) {
        Route.INICIO -> HomeScreen(this)
        Route.DEPORTES -> SportsScreen(this, r.arg)
        Route.VIDEOS -> VideosScreen(this)
        Route.ECONOMIA -> EconomyScreen(this)
        Route.MAS -> MoreScreen(this)
        Route.MARCADOR -> ScoreScreen(this, r.arg)
        Route.PARTIDOS -> MatchesScreen(this)
        Route.VALOR -> QuoteScreen(this, r.arg)
        Route.MI_BOLSA -> PortfolioScreen(this)
        Route.CANALES -> ChannelsScreen(this)
        Route.JUGADORES -> PlayersScreen(this)
        Route.JUGADOR -> PlayerScreen(this, r.arg)
        Route.BUSCAR -> SearchScreen(this)
        Route.GUARDADOS -> SavedScreen(this)
        Route.LECTOR -> ReaderScreen(this, r.arg)
        Route.AJUSTES -> SettingsScreen(this)
        Route.FUENTES -> com.imanol.studio.screens.SourcesScreen(this)
        else -> HomeScreen(this)
    }

    private fun show(animate: Boolean) {
        screen?.onHide()
        val e = stack.last()
        val s = make(e.route)
        screen = s
        header.setTitle(s.title)
        header.showBack(stack.size > 1)
        tabBar.select(s.tab, animate)

        val rv = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(context)
            itemAnimator = null
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            // La lista se queda el foco para no saltar a una tarjeta del final al abrir.
            descendantFocusability = android.view.ViewGroup.FOCUS_BEFORE_DESCENDANTS
            isFocusable = true
        }
        val ad = RowsAdapter()
        rv.adapter = ad
        userScrolled = false
        rv.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(r: RecyclerView, state: Int) { if (state == RecyclerView.SCROLL_STATE_DRAGGING) userScrolled = true }
        })
        rv.addItemDecoration(RowsSpacing(ad))
        Enter.fresh = animate && Look.anim
        ad.submit(s.rows())
        e.state?.let { rv.layoutManager?.onRestoreInstanceState(it) }
        content.removeAllViews()
        content.addView(rv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        if (Build.VERSION.SDK_INT >= 28) content.accessibilityPaneTitle = s.title
        list = rv
        adapter = ad
        rv.requestFocus()
        updatePadding()
        if (animate && Look.anim) {
            // Al entrar: aparece y sube 12 dp en 320 ms.
            rv.alpha = 0f
            rv.translationY = dpf(12f)
            rv.animate().alpha(1f).translationY(0f).setDuration(320).setInterpolator(PathInterpolator(0.2f, 0.8f, 0.2f, 1f)).start()
        }
        rv.postDelayed({ Enter.fresh = false }, 700)
        if (resumed) s.onShow()
    }

    private fun saveScroll() {
        stack.lastOrNull()?.state = list?.layoutManager?.onSaveInstanceState()
    }

    override fun go(route: Route) {
        if (stack.last().route == route) return
        saveScroll()
        stack += Entry(route)
        show(true)
    }

    override fun replace(route: Route) {
        stack[stack.lastIndex] = Entry(route)
        show(true)
    }

    override fun tab(index: Int) {
        val r = Route(Route.TABS[index])
        if (stack.size == 1 && stack[0].route == r) {
            list?.smoothScrollToPosition(0)
            return
        }
        stack.clear()
        stack += Entry(r)
        show(true)
    }

    override fun back() {
        if (fullView != null) { exitFullscreen(); return }
        if (popup != null) { closePopup(true); return }
        when {
            stack.size > 1 -> { stack.removeAt(stack.lastIndex); show(true) }
            stack[0].route.name != Route.INICIO -> tab(0)
            else -> finish()
        }
    }

    override fun refresh() {
        val s = screen ?: return
        Enter.fresh = false
        header.setTitle(s.title)
        adapter?.submit(s.rows())
    }

    // ---------- Noticia en ventana emergente de cristal ----------

    private var popup: View? = null

    override fun showNews(id: String) {
        val n = com.imanol.studio.screens.findNews(this, id) ?: return
        val first = popup == null
        popup?.let { root.removeView(it) }
        val k = prefs.readerScale
        val saved = prefs.isSaved(n.id)
        val dim = FrameLayout(this).apply {
            setBackgroundColor(if (Look.blurReal) 0x66000000 else 0xB3000000.toInt())
            isClickable = true
            setOnClickListener { closePopup(true) }
            if (Build.VERSION.SDK_INT >= 28) accessibilityPaneTitle = "Noticia"
        }
        val card = vbox(12).apply {
            background = com.imanol.studio.ui.GlassDrawable(dpf(28f), Look.toastBg)
            clipToOutline = true
            pad(22, 24, 22, 18)
            isClickable = true
            add(text(n.tag, 0.8f * k, com.imanol.studio.ui.Weight.BOLD, Look.muted))
            add(title(n.title, 1.4f * k).apply { setLineSpacing(0f, 1.1f); accessibilityHeading() })
            add(text(n.source + ", " + Fmt.ago(n.time), 0.8f * k, color = Look.muted))
            if (n.lang != "es" && n.original == null) {
                val lang = com.imanol.studio.data.NewsFilter.LANG_NAME[n.lang] ?: n.lang
                add(text("En $lang: la traducción llegará en unos minutos.", 0.75f * k, color = Look.muted))
            }
            n.original?.let { orig ->
                val from = com.imanol.studio.data.NewsFilter.LANG_NAME[n.lang] ?: n.lang
                add(text("Traducido del $from. Original: «$orig»", 0.75f * k, color = Look.muted).apply { setLineSpacing(0f, 1.3f) })
            }
            val actions = hbox(8)
            actions.add(button(if (saved) "Guardado" else "Guardar", com.imanol.studio.ui.Btn.GLASS, 0.8f, 48) {
                val now = prefs.toggleSaved(n)
                say(if (now) "Guardado. Lo tienes en Más, Guardados." else "Quitado de Guardados.")
                refresh(); showNews(n.id)
            }, WRAP, WRAP)
            actions.add(button("Compartir", com.imanol.studio.ui.Btn.GLASS, 0.8f, 48) { share(n.title, n.link) }, WRAP, WRAP)
            actions.add(button("A−", com.imanol.studio.ui.Btn.GLASS, 0.8f, 48) { prefs.readerScale = (k - 0.15f).coerceAtLeast(0.85f); showNews(n.id) }
                .apply { contentDescription = "Letra más pequeña" }, WRAP, WRAP)
            actions.add(button("A+", com.imanol.studio.ui.Btn.GLASS, 1f, 48) { prefs.readerScale = (k + 0.15f).coerceAtMost(1.6f); showNews(n.id) }
                .apply { contentDescription = "Letra más grande" }, WRAP, WRAP)
            add(android.widget.HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(actions) })
            // Nunca se copia el texto de la noticia: solo el titular y el enlace.
            add(button("Abrir en la web original", com.imanol.studio.ui.Btn.PRIMARY) { openUrl(n.link) })
            add(button("Cerrar", com.imanol.studio.ui.Btn.GHOST, 0.85f, 48) { closePopup(true) })
        }
        val scroll = android.widget.ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(card) }
        dim.addView(scroll, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER).apply {
            leftMargin = dp(18); rightMargin = dp(18); topMargin = insetTop + dp(24); bottomMargin = insetBottom + dp(24)
        })
        root.addView(dim, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        popup = dim
        listOf(content, header, tabBar).forEach { it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
        if (Build.VERSION.SDK_INT >= 31 && Look.glass) {
            // Cristal líquido de verdad: lo de detrás se desenfoca.
            val blur = android.graphics.RenderEffect.createBlurEffect(dpf(20f), dpf(20f), android.graphics.Shader.TileMode.CLAMP)
            listOf(content, header, tabBar).forEach { it.setRenderEffect(blur) }
        }
        if (first && Look.anim) {
            dim.alpha = 0f
            dim.animate().alpha(1f).setDuration(200).start()
            scroll.scaleX = 0.9f; scroll.scaleY = 0.9f; scroll.alpha = 0f
            scroll.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(340).setInterpolator(android.view.animation.OvershootInterpolator(1.2f)).start()
        }
    }

    private fun closePopup(animate: Boolean) {
        val p = popup ?: return
        popup = null
        if (fullView != null) exitFullscreen()
        player?.let { w -> w.loadUrl("about:blank"); w.destroy() }
        player = null
        if (Build.VERSION.SDK_INT >= 31) listOf(content, header, tabBar).forEach { it.setRenderEffect(null) }
        listOf(content, header, tabBar).forEach { it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO }
        if (animate && Look.anim) p.animate().alpha(0f).setDuration(180).withEndAction { root.removeView(p) }.start()
        else root.removeView(p)
    }

    // ---------- Aspecto ----------

    override fun restyle(recreate: Boolean) {
        if (recreate) {
            saveScroll()
            recreate()
            return
        }
        Look.load(this, prefs)
        applyChrome()
    }

    private fun applyChrome() {
        header.restyle()
        tabBar.restyle()
        tabBar.showLabels(prefs.on("navNames"))
        updateTicker()
    }

    private var tickerSig = ""

    private fun updateTicker() {
        val pins = pinnedQuotes(this)
        header.showTicker(prefs.on("ticker") && pins.isNotEmpty())
        val sig = pins.joinToString { it.id + it.price + it.pct } + prefs.changeInPoints + Look.anim
        if (sig == tickerSig) return
        tickerSig = sig
        header.ticker.setItems(pins.map {
            TickerView.Item(it.id, it.name, Fmt.num(it.price, it.decimals), (if (it.pct >= 0) "▲ " else "▼ ") + changeText(it, prefs.changeInPoints),
                Look.changeColor(it.pct), spokenQuote(it))
        })
    }

    // ---------- Avisos, enlaces, vídeos y compartir ----------

    override fun say(message: String) {
        toast.removeCallbacks(hideToast)
        toast.text = message
        toast.visibility = View.VISIBLE
        toast.alpha = 1f
        toast.postDelayed(hideToast, 2600)
    }

    override fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            say("No hay ninguna app para abrir el enlace.")
        }
    }

    // ---------- Vídeos y shorts dentro de la app (reproductor oficial de YouTube) ----------

    private var player: android.webkit.WebView? = null
    private var fullView: View? = null
    private var fullCallback: android.webkit.WebChromeClient.CustomViewCallback? = null

    /** Lo llama la página del reproductor si YouTube no deja ver el vídeo fuera de su web. */
    inner class PlayerBridge(private val video: com.imanol.studio.data.Video) {
        @android.webkit.JavascriptInterface
        fun error(code: Int) = root.post {
            if (popup == null) return@post
            closePopup(false)
            say(if (code == 101 || code == 150 || code == 153) "Este canal no deja ver sus vídeos fuera de YouTube. Lo abro allí." else "No se ha podido cargar el vídeo. Lo abro en YouTube.")
            openInYouTube(video.id)
        }
    }

    override fun openVideo(video: com.imanol.studio.data.Video) {
        if (video.sample) { say("Vídeo de ejemplo."); return }
        if (prefs.on("wifi") && !onWifi()) {
            say("Ahora no tienes wifi. Puedes quitar «Vídeos solo con wifi» en Ajustes.")
            return
        }
        showVideo(video, big = false)
    }

    private fun showVideo(v: com.imanol.studio.data.Video, big: Boolean) {
        closePopup(false)
        val dim = FrameLayout(this).apply {
            setBackgroundColor(if (Look.blurReal) 0x80000000.toInt() else 0xCC000000.toInt())
            isClickable = true
            setOnClickListener { closePopup(true) }
            if (Build.VERSION.SDK_INT >= 28) accessibilityPaneTitle = "Vídeo"
        }
        val web = android.webkit.WebView(this).apply {
            setBackgroundColor(0xFF000000.toInt())
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            addJavascriptInterface(PlayerBridge(v), "Studio")
            webChromeClient = object : android.webkit.WebChromeClient() {
                // Botón de pantalla completa del propio reproductor: se gira el móvil si es un vídeo horizontal.
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    fullView = view; fullCallback = callback
                    root.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    if (!v.short) requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
                override fun onHideCustomView() = exitFullscreen()
            }
            contentDescription = "Reproductor: " + v.title
        }
        // Reproductor oficial (IFrame API de YouTube). La dirección base hace de «origen» de la inserción.
        val html = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>html,body{margin:0;height:100%;background:#000}#p{width:100%;height:100%}</style></head><body><div id="p"></div>
            <script src="https://www.youtube.com/iframe_api"></script><script>
            function onYouTubeIframeAPIReady(){new YT.Player('p',{width:'100%',height:'100%',videoId:'${v.id}',
            playerVars:{autoplay:1,playsinline:1,rel:0,modestbranding:1,hl:'es'},
            events:{onError:function(e){Studio.error(e.data)}}})}</script></body></html>"""
        web.loadDataWithBaseURL("https://studio-imanol.netlify.app/", html, "text/html", "utf-8", null)
        player = web

        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val card = vbox(10).apply {
            background = com.imanol.studio.ui.GlassDrawable(dpf(if (big) 0f else 28f), Look.toastBg)
            clipToOutline = true
            isClickable = true
            setPadding(if (big) 0 else dp(14), if (big) insetTop + dp(8) else dp(14), if (big) 0 else dp(14), if (big) insetBottom + dp(8) else dp(12))
        }
        // Vídeos 16:9; shorts 9:16 (como mucho el 60 % de la pantalla si no está agrandado).
        val cardW = if (big) screenW else screenW - dp(36) - dp(28)
        val webH = when {
            big -> FrameLayout.LayoutParams.MATCH_PARENT
            v.short -> minOf(cardW * 16 / 9, (screenH * 0.6f).toInt())
            else -> cardW * 9 / 16
        }
        val webW = if (v.short && !big) webH * 9 / 16 else android.widget.LinearLayout.LayoutParams.MATCH_PARENT
        card.addView(web, android.widget.LinearLayout.LayoutParams(webW, if (big) 0 else webH, if (big) 1f else 0f).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL })
        val info = vbox(2).apply { setPadding(dp(if (big) 16 else 4), 0, dp(if (big) 16 else 4), 0) }
        info.add(text(v.channel + if (v.short) " · Short" else "", 0.75f, com.imanol.studio.ui.Weight.BOLD, Look.muted, lines = 1))
        info.add(text(v.title, 0.95f, com.imanol.studio.ui.Weight.MEDIUM, lines = if (big) 1 else 2))
        card.add(info)
        val actions = hbox(8).apply { setPadding(dp(if (big) 12 else 0), 0, dp(if (big) 12 else 0), 0) }
        actions.add(button("YouTube", com.imanol.studio.ui.Btn.GLASS, 0.8f, 48) { closePopup(false); openInYouTube(v.id) }
            .apply { contentDescription = "Abrir en la app de YouTube" }, 0, WRAP, 1f)
        actions.add(button("Cerrar", com.imanol.studio.ui.Btn.PRIMARY, 0.8f, 48) { closePopup(true) }, 0, WRAP, 1f)
        card.add(actions)

        val lp = if (big) FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        else FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER).apply { leftMargin = dp(18); rightMargin = dp(18) }
        dim.addView(card, lp)
        root.addView(dim, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        popup = dim
        listOf(content, header, tabBar).forEach { it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
        if (Build.VERSION.SDK_INT >= 31 && Look.glass) {
            val blur = android.graphics.RenderEffect.createBlurEffect(dpf(20f), dpf(20f), android.graphics.Shader.TileMode.CLAMP)
            listOf(content, header, tabBar).forEach { it.setRenderEffect(blur) }
        }
        if (Look.anim && !big) {
            card.scaleX = 0.92f; card.scaleY = 0.92f; card.alpha = 0f
            card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(320).setInterpolator(android.view.animation.OvershootInterpolator(1.1f)).start()
        }
    }

    private fun exitFullscreen() {
        fullView?.let { root.removeView(it) }
        fullView = null
        fullCallback?.onCustomViewHidden()
        fullCallback = null
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    private fun openInYouTube(videoId: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$videoId")))
        } catch (_: ActivityNotFoundException) {
            openUrl("https://www.youtube.com/watch?v=$videoId")
        }
    }

    private fun onWifi(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    override fun share(title: String, link: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "$title\n$link")
        }
        try {
            startActivity(Intent.createChooser(send, "Compartir"))
        } catch (_: ActivityNotFoundException) {
            say("No hay ninguna app para compartir.")
        }
    }

}
