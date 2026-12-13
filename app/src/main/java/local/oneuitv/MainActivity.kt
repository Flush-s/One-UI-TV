package local.oneuitv

import android.app.Activity
import android.app.role.RoleManager
import android.animation.ValueAnimator
import android.graphics.drawable.ColorDrawable
import android.view.KeyEvent
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Toast
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.FrameLayout
import android.widget.ImageView

class MainActivity : Activity() {
    val prefs by lazy { getSharedPreferences("launcher", MODE_PRIVATE) }
    val repo by lazy { AppRepository(this) }
    var editingId = ""
    var folderId = ""
    var adding = false
    private var screen = "home"
    private val history = mutableListOf<Pair<String, Int>>()
    private var stopped = false
    private val shade = ColorDrawable()
    private var shadeTransition: ValueAnimator? = null
    private val timers = Handler(Looper.getMainLooper())
    private var rendered: String? = null
    private var dimmed = false
    private var resumed = false
    internal var constrained = false
        private set
    private fun updateBudget() {
        val manager = getSystemService(android.app.ActivityManager::class.java) ?: return
        val info = android.app.ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        constrained = manager.isLowRamDevice || info.lowMemory
    }
    private var wakeKey = KeyEvent.KEYCODE_UNKNOWN
    internal val showingHome get() = screen == "home"
    private val dim = Runnable {
        if (showingHome && hasWindowFocus()) {
            dimmed = true
            applyPanelBrightness(true)
        }
    }
    private val ambient = Runnable {
        if (showingHome && hasWindowFocus() && !isFinishing) go("ambient")
    }
    private val sleep = Runnable {
        if (resumed) {
            expireSleepTimer()
            if (hasWindowFocus() && screen != "black") {
                if (screen == "ambient") back()
                go("black")
            }
        }
    }
    internal fun syncSleepTimer() {
        timers.removeCallbacks(sleep)
        val end = sleepDeadline()
        if (!resumed || end <= 0L) return
        val left = end - SystemClock.elapsedRealtime()
        if (left > 0) timers.postDelayed(sleep, left) else expireSleepTimer()
    }
    private val minute = object : Runnable {
        override fun run() {
            if (!resumed) return
            if (syncNight()) {
                applyPanelBrightness(true)
                if (screen in listOf("home", "quick", "schedule", "ambient")) refresh()
            }
            tickWallpaper()
            timers.postDelayed(this, 60000L - System.currentTimeMillis() % 60000L)
        }
    }

    private fun resetIdle() {
        timers.removeCallbacks(ambient)
        timers.removeCallbacks(dim)
        if (dimmed) {
            dimmed = false
            applyPanelBrightness(true)
        }
        if (!resumed || !showingHome) return
        val delay = prefs.getInt("ambientMinutes", 0)
        if (delay > 0) timers.postDelayed(ambient, delay * 60000L)
        if (prefs.getBoolean("idleDim", false)) timers.postDelayed(dim, 120000L)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        resetIdle()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) resetIdle()
    }

    private var menuDown = false
    private var menuHeld = false
    private fun controlPanel(toggle: Boolean) {
        if (screen == "ambient" || screen == "black") back()
        if (screen == "quick") {
            if (toggle) back()
        } else go("quick")
    }

    private fun handlePanelIntent(request: Intent) {
        when (request.action) {
            "android.app.action.OPEN_NOTIFICATION_HANDLER_PANEL" -> controlPanel(false)
            "android.app.action.TOGGLE_NOTIFICATION_HANDLER_PANEL" -> controlPanel(!stopped)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_SETTINGS || event.keyCode == KeyEvent.KEYCODE_NOTIFICATION) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) controlPanel(true)
            return true
        }
        // Defer the short Menu action until release, so a hold never flashes Edge.
        if (event.keyCode == KeyEvent.KEYCODE_MENU && screen != "ambient" && screen != "black") {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    menuDown = true
                    menuHeld = false
                } else if (menuDown && !menuHeld && (event.isLongPress ||
                    event.eventTime - event.downTime >= android.view.ViewConfiguration.getLongPressTimeout())) {
                    menuHeld = true
                    controlPanel(true)
                }
            } else if (event.action == KeyEvent.ACTION_UP && menuDown) {
                menuDown = false
                if (!menuHeld && !event.isCanceled) {
                    if (event.eventTime - event.downTime >= android.view.ViewConfiguration.getLongPressTimeout())
                        controlPanel(true)
                    else if (showingHome && prefs.getBoolean("edge", true)) go("edge")
                }
            }
            return true
        }
        if (wakeKey != KeyEvent.KEYCODE_UNKNOWN && event.keyCode == wakeKey) {
            if (event.action == KeyEvent.ACTION_UP) wakeKey = KeyEvent.KEYCODE_UNKNOWN
            return true
        }
        if ((screen == "ambient" || screen == "black") && event.action == KeyEvent.ACTION_DOWN) {
            wakeKey = event.keyCode
            back()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            repo.trimIcons()
            if (level < android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
                constrained = true
                window.decorView.findViewWithTag<RibbonView>("wallpaper")?.apply {
                    drift?.cancel()
                    setRenderEffect(null)
                }
            }
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        updateBudget()
        syncNight()
        render(110)
        // The content container survives setContentView. Its foreground is drawn
        // over all pages without adding a view to D-pad or touch navigation.
        requireNotNull(findViewById<View>(android.R.id.content)).apply {
            foregroundGravity = Gravity.FILL
            foreground = shade
        }
        applyPanelBrightness()
        handlePanelIntent(intent)
    }

    internal fun applyPanelBrightness(animate: Boolean = false) {
        shadeTransition?.cancel()
        shadeTransition = null
        val base = launcherShadeColor()
        val target = if (dimmed) android.graphics.Color.argb(
            255 - (255 - (base ushr 24)) * 55 / 100, 0, 0, 0) else base
        if (shade.color == target) return
        if (!animate || prefs.getInt("motionMs", 150) <= 0 || !ValueAnimator.areAnimatorsEnabled()) {
            shade.color = target
            return
        }
        shadeTransition = ValueAnimator.ofArgb(shade.color, target).apply {
            duration = if (prefs.getBoolean("lightweight", true)) 150L else 240L
            addUpdateListener { shade.color = it.animatedValue as Int }
            start()
        }
    }

    override fun onPause() {
        menuDown = false
        resumed = false
        timers.removeCallbacksAndMessages(null)
        super.onPause()
    }

    override fun onStop() {
        shadeTransition?.end()
        shadeTransition = null
        stopped = true
        super.onStop()
    }

    private var spokenQuery: String? = null

    @Deprecated("Platform speech result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 19100 && resultCode == RESULT_OK) acceptAmbientPhotos(data)
        if (requestCode == 10100 && resultCode == RESULT_OK && screen == "search") {
            spokenQuery = data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()?.take(100)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            spokenQuery = null
            go("home")
        } else handlePanelIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        wakeKey = KeyEvent.KEYCODE_UNKNOWN
        syncSleepTimer()
        resetIdle()
        minute.run()
        if (stopped) {
            stopped = false
            updateBudget()
            repo.refreshPackages()
            refresh()
        }
        spokenQuery?.let {
            if (screen == "search") findViewById<android.widget.EditText>(1000)?.setText(it)
            spokenQuery = null
        }
    }

    fun go(page: String) {
        if (page == screen) return
        if (page == "editor") repo.beginMoves()
        if (page == "home") {
            repo.cancelMoves()
            adding = false
            editingId = ""
        }
        if (page == "home") history.clear() else history.add(screen to (window.decorView.findFocus()?.id ?: View.NO_ID))
        screen = page
        render(if (page == "home") 110 else View.NO_ID)
    }

    fun refresh() = render(window.decorView.findFocus()?.id ?: View.NO_ID)

    private fun render(focus: Int) {
        val page = when (screen) {
            "apps" -> appsScreen()
            "settings" -> settingsScreen()
            "themes" -> themesScreen()
            "performance" -> performanceScreen()
            "care" -> careScreen()
            "personal" -> personalScreen()
            "ambient" -> ambientScreen()
            "schedule" -> scheduleScreen()
            "timer" -> timerScreen()
            "black" -> View(this).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                isFocusable = true
                contentDescription = "Таймер сна. Нажмите стрелку для возврата"
            }
            "remote" -> remoteScreen()
            "music" -> musicScreen()
            "quick" -> quickScreen()
            "edge" -> edgeScreen()
            "desktop" -> desktopScreen()
            "brief" -> briefScreen()
            "search" -> searchScreen()
            "inputs" -> inputsScreen()
            "editor" -> editorScreen()
            "hidden" -> hiddenScreen()
            "folder" -> folderScreen()
            else -> homeScreen()
        }
        setContentView(page)
        if (rendered != screen) {
            if (rendered != null && screen != "black") animatePageIn(page)
            rendered = screen
            resetIdle()
        }
        if (page.findViewById<View>(focus)?.requestFocus() != true && !page.restoreDefaultFocus()) {
            page.post {
                if (page.isAttachedToWindow && !page.hasFocus() && !page.restoreDefaultFocus()) {
                    page.getFocusables(View.FOCUS_FORWARD).firstOrNull { it.isEnabled }?.requestFocus()
                }
            }
        }
    }

    @Deprecated("TV remote")
    override fun onBackPressed() = back()

    fun back() {
        if (screen == "apps") adding = false
        if (screen == "editor") {
            repo.cancelMoves()
            editingId = ""
        }
        val previous = history.removeLastOrNull()
        if (previous == null) {
            val isHome = intent.hasCategory(Intent.CATEGORY_HOME) ||
                getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true
            if (!isHome) finish()
            return
        }
        screen = previous.first
        render(previous.second)
    }

    fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    fun settings(action: String) {
        runCatching { startActivity(Intent(action)) }.onFailure {
            if (action != Settings.ACTION_SETTINGS) settings(Settings.ACTION_SETTINGS)
            else message("Настройки недоступны")
        }
    }

    fun launch(app: TvApp) {
        if (app.id.startsWith("@folder")) {
            folderId = app.id
            go("folder")
            return
        }
        when (app.id) {
            "@apps" -> go("apps")
            "@inputs" -> inputMenu()
            else -> repo.launch(app)
        }
    }


    fun tileMenu(app: TvApp) = showTileMenu(app)

    fun inputMenu() = go("inputs")

    internal fun addVoKino(host: FrameLayout) {
        if (!showingHome) return
        loadVoKino(host) { cards ->
            if (cards.isEmpty()) return@loadVoKino
            val tile = host.putUi(uiBox().apply { background = glass(45) }, 0, 0, 700, 178)
            val poster = tile.putUi(ImageView(this).apply {
                background = glass(28)
                clipToOutline = true
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, 17, 15, 126, 148)
            val heading = tile.putUi(uiText("", 25, true).apply { setTextColor(accent()) }, 165, 12, 513, 37)
            val title = tile.putUi(uiText("", 33, true), 165, 48, 506, 48)
            val subtitle = tile.putUi(uiText("", 26), 165, 95, 506, 37)
            tile.putUi(View(this).apply { background = glass(6, 0x44ffffff, 0x44ffffff, 0) }, 165, 143, 496, 9)
            val progress = tile.putUi(View(this).apply { background = glass(6, accent(), accent(), 0) }, 165, 143, 1, 9)
            var index = 0
            fun display() {
                val card = cards[index]
                if (card.poster != null) poster.setImageBitmap(card.poster)
                else poster.setImageDrawable(repo.apps().firstOrNull { it.id == "ru.vokino.web.beta" }?.icon)
                heading.text = "Продолжить в VoKino" + if (cards.size > 1) "   ·   ${index+1}/${cards.size}  ›" else ""
                title.text = card.title
                subtitle.text = listOf(card.episode, "${card.percent}%").filter { it.isNotBlank() }.joinToString("   ·   ")
                progress.layoutParams = progress.layoutParams.apply { width = px(496) * card.percent / 100 }
                tile.contentDescription = "${heading.text}. ${title.text}. ${subtitle.text}"
            }
            display()
            uiButton(tile, 16300) { openVoKino(cards[index]) }
            tile.setOnKeyListener { _, key, event ->
                val delta = when (key) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> -1
                    KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                    else -> return@setOnKeyListener false
                }
                if (index + delta !in cards.indices) return@setOnKeyListener false
                if (event.action == KeyEvent.ACTION_DOWN) {
                    index += delta
                    display()
                }
                true
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU && screen == "home" && prefs.getBoolean("edge", true)) {
            if (event.repeatCount == 0) go("edge")
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
