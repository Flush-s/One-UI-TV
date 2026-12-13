package local.oneuitv

import android.graphics.RenderEffect
import android.graphics.Shader
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout

internal fun MainActivity.panelBackdrop(dim: Int = 0x47030a16, blur: Boolean = true): FrameLayout {
    val page = uiBox()
    val home = homeScreen() as ViewGroup
    home.getFocusables(View.FOCUS_FORWARD).forEach { it.isFocusedByDefault = false }
    home.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
    home.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    home.isFocusable = false
    if (blur && !prefs.getBoolean("lightweight", true) && prefs.getBoolean("soften", false)) {
        val radius = px(6).coerceAtLeast(1).toFloat()
        home.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
    }
    page.addView(home, -1, -1)
    page.addView(View(this).apply {
        setBackgroundColor(dim)
        setOnClickListener { back() }
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, -1, -1)
    return page
}

fun MainActivity.edgeScreen(): View {
    val page = panelBackdrop()
    val rail = page.putUi(uiBox().apply { background = glass(111) }, 1655, 47, 226, 986)
    val favorites = repo.favorites().take(4)
    val label = page.putUi(uiText("", 33, centered = true).apply {
        background = glass(43)
        visibility = View.INVISIBLE
    }, 1311, 0, 340, 85)

    fun bind(view: View, key: Int, title: String, y: Int, action: () -> Unit) {
        view.contentDescription = title
        uiButton(view, key, action)
        view.whenFocused {
            label.text = title
            label.translationY = px(y + 47).toFloat()
            label.visibility = View.VISIBLE
        }
        view.setOnKeyListener { _, code, event ->
            if (code == KeyEvent.KEYCODE_DPAD_LEFT && event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) back()
                true
            } else false
        }
    }
    val start = 65 + (4 - favorites.size) * 70
    favorites.forEachIndexed { index, app ->
        val y = start + 147 * index
        val tile = rail.putUi(appIcon(app, 124), 51, y, 124, 124)
        bind(tile, 9100 + index, app.label, y + 20) { launch(app) }
        tile.isFocusedByDefault = index == 0
    }
    rail.putUi(View(this).apply { setBackgroundColor(0x66ffffff) }, 40, 673, 146, 3)
    val hdmi = rail.putUi(uiBox(), 52, 691, 122, 114)
    hdmi.putUi(uiIcon("hdmi", 80), 21, 17, 80, 80)
    bind(hdmi, 9110, "Источники", 705) { inputMenu() }
    hdmi.isFocusedByDefault = favorites.isEmpty()
    val settings = rail.putUi(uiBox(), 52, 810, 122, 114)
    settings.putUi(uiIcon("settings", 79), 22, 17, 79, 79)
    bind(settings, 9111, "Настройки", 825) { go("settings") }
    return page
}
