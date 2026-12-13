package local.oneuitv

import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.view.KeyEvent
import android.view.View
import java.util.WeakHashMap

private class CatalogState(var category: Int = 0, var page: Int = 0, var selected: String? = null)
private val catalogs = WeakHashMap<MainActivity, MutableMap<String, CatalogState>>()

@Suppress("DEPRECATION")
private fun MainActivity.categoryOf(app: TvApp): Int {
    val type = runCatching { packageManager.getApplicationInfo(app.id, 0).category }.getOrNull()
    val name = (app.originalLabel + " " + app.id).lowercase()
    return when {
        type == ApplicationInfo.CATEGORY_GAME -> 3
        type == ApplicationInfo.CATEGORY_AUDIO -> 2
        type == ApplicationInfo.CATEGORY_VIDEO -> 1
        listOf("музык", "music", "spotify", "радио", "radio").any { it in name } -> 2
        listOf("racing", "game", "игр").any { it in name } -> 3
        listOf("youtube", "video", "видео", "кино", "кион", "kion", "start", "vokino", "rutube").any { it in name } -> 1
        else -> 4
    }
}

fun MainActivity.appsScreen(): View = catalogPage(if (adding) "add" else "apps")
fun MainActivity.hiddenScreen(): View = catalogPage("hidden")
fun MainActivity.folderScreen(): View = catalogPage(folderId)

private fun MainActivity.catalogPage(mode: String): View {
    val full = mode == "apps" || mode == "add"
    val page = uiPage(when (mode) {
        "hidden" -> "Скрытые приложения"
        "add" -> "Добавить в избранное"
        "apps" -> "Приложения"
        else -> prefs.getString("alias.$mode", null) ?: "Папка"
    })
    val data = when {
        full -> repo.apps()
        mode == "hidden" -> repo.hidden()
        else -> repo.folder(mode)
    }
    val state = catalogs.getOrPut(this) { mutableMapOf() }.getOrPut(mode) { CatalogState() }
    val categories = listOf("Все", "Видео", "Музыка", "Игры", "Другие")
    val grid = page.putUi(uiBox(), 77, 387, 1764, 658)
    val filters = page.putUi(uiBox(), 81, 237, 1175, 95)
    val types by lazy { data.associate { it.id to categoryOf(it) } }
    fun render(desired: Int? = null) {
        grid.removeAllViews()
        val list = if (state.category == 0) data else data.filter { types[it.id] == state.category }
        if (list.isEmpty()) {
            grid.putUi(uiText("Здесь пока нет приложений", 50, centered = true), 0, 144, 1764, 101)
            if (!full) {
                val close = grid.putUi(uiText("Назад", 44, centered = true).apply { background = glass() },
                    697, 289, 370, 97)
                uiButton(close, 239) { back() }
                close.isFocusedByDefault = true
            } else filters.getChildAt(state.category)?.isFocusedByDefault = true
            return
        }
        val index = list.indexOfFirst { it.id == state.selected }
        if (desired == null && index >= 0) state.page = index / 12
        val pages = (list.size + 11) / 12
        state.page = state.page.coerceIn(0, pages - 1)
        val visible = list.drop(state.page * 12).take(12)
        visible.forEachIndexed { i, app ->
            val tile = launchTile(app, 210 + i, 219, 291)
            grid.putUi(tile, 294 * (i % 6), 315 * (i / 6), 291, 294)
            tile.isFocusedByDefault = i == if (index >= 0) index % 12 else 0
            tile.whenFocused { state.selected = app.id }
            if (i < 6 && full) tile.nextFocusUpId = 202 + state.category
            if (mode == "hidden" || mode == "add") {
                tile.setOnLongClickListener(null)
                tile.isLongClickable = false
                val pinned = mode == "add" && repo.isPinned(app.id)
                if (pinned) {
                    tile.putUi(uiIcon("check", 49, Color.BLACK).apply {
                        background = glass(25, accent(), accent(), 0)
                    }, 214, 9, 49, 49)
                }
                tile.setOnClickListener {
                    if (mode == "hidden") {
                        repo.restore(app)
                        message("Приложение возвращено в каталог")
                        refresh()
                    } else pinFromCatalog(app)
                }
            }
            tile.setOnKeyListener { _, key, event ->
                val delta = when {
                    key == KeyEvent.KEYCODE_PAGE_DOWN -> 1
                    key == KeyEvent.KEYCODE_PAGE_UP -> -1
                    key == KeyEvent.KEYCODE_DPAD_RIGHT && i % 6 == 5 -> 1
                    key == KeyEvent.KEYCODE_DPAD_LEFT && i % 6 == 0 -> -1
                    else -> 0
                }
                if (event.action == KeyEvent.ACTION_DOWN && delta != 0 && state.page + delta in 0 until pages) {
                    if (event.repeatCount == 0) {
                        state.page += delta
                        render(i / 6 * 6 + if (delta > 0) 0 else 5)
                    }
                    true
                } else false
            }
        }
        if (pages > 1) grid.putUi(uiText("${state.page + 1} / $pages", 29, centered = true), 754, 619, 256, 39)
        if (desired != null) grid.getChildAt(desired.coerceAtMost(visible.lastIndex)).requestFocus()
    }
    if (full) {
        page.putUi(uiIconButton("search", 200) { go("search") }, 1418, 58, 96, 96)
        page.putUi(uiIconButton("more", 201) { go("hidden") }, 1541, 58, 96, 96)
            .contentDescription = "Скрытые приложения"
        filters.background = glass(49)
        fun updateTabs() {
            for (i in categories.indices) {
                val tab = filters.getChildAt(i) as android.widget.TextView
                tab.isSelected = i == state.category
                tab.isFocusedByDefault = false
            }
        }
        categories.forEachIndexed { i, name ->
            val tab = filters.putUi(uiText(name, 39, centered = true), 15 + i * 231, 8, 218, 79)
            focusKey(tab, 202 + i, category = true) {
                state.category = i
                state.selected = null
                state.page = 0
                updateTabs()
                render()
                if (grid.getChildAt(0)?.isFocusable == true) grid.getChildAt(0).requestFocus()
            }
        }
        updateTabs()
    } else {
        val hint = if (mode == "hidden") "Выберите приложение, чтобы вернуть его в каталог" else "Приложения в папке"
        page.putUi(uiText(hint, 41), 91, 214, 1710, 110)
    }
    render()
    return page
}
