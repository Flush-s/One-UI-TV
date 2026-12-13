package local.oneuitv

import android.graphics.Color
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import java.util.WeakHashMap

internal fun MainActivity.launchTile(app: TvApp, key: Int, size: Int, width: Int): FrameLayout {
    val tile = uiBox()
    val icon = if (app.id == "@add") {
        uiBox().apply {
            background = glass(size / 4)
            putUi(uiIcon("plus", size / 2), size / 4, size / 4, size / 2, size / 2)
        }
    } else appIcon(app, size)
    val left = (width - size) / 2
    tile.putUi(icon, left, 1, size, size)
    val label = if (prefs.getBoolean("labels", true) || app.id == "@add") {
        val compact = size <= 135
        tile.putUi(uiText(app.label, when { compact -> 27; size > 190 -> 36; else -> 31 }, centered = true),
            4, size + if (compact) 15 else 26, width - 8, if (compact) 36 else 46)
    } else null
    tile.contentDescription = app.label
    tile.id = key
    bindAppFocus(tile, icon, label)
    tile.setOnClickListener { launch(app) }
    tile.setOnLongClickListener { tileMenu(app); true }
    return tile
}

private class StripPosition(var id: String? = null, var start: Int = 0)
private val positions = WeakHashMap<MainActivity, StripPosition>()
private val addedApp = WeakHashMap<MainActivity, String>()

internal fun MainActivity.pinFromCatalog(app: TvApp, fromSearch: Boolean = false) {
    if (repo.isPinned(app.id)) {
        message("Уже в избранном")
        return
    }
    repo.togglePin(app)
    if (!repo.isPinned(app.id)) return
    addedApp[this] = app.id
    if (fromSearch) back()
    adding = false
    back()
}

internal fun MainActivity.openCatalogForAdding() {
    adding = true
    go("apps")
}

private fun MainActivity.rows() = prefs.getInt("homeRows", 1).coerceIn(1, 3)

internal fun MainActivity.favoriteStrip(page: FrameLayout, editing: Boolean = false) {
    val rows = rows()
    val scale = prefs.getInt("iconSize", 1).coerceIn(0, 2)
    val size = when (rows) {
        3 -> intArrayOf(94, 109, 121)[scale]
        2 -> intArrayOf(132, 150, 166)[scale]
        else -> intArrayOf(148, 180, 205)[scale]
    }
    val columns = 9 - scale
    val count = columns * rows
    val step = 1824 / columns
    val pitch = when (rows) { 3 -> 188; 2 -> 257; else -> 295 }
    val top = if (editing) intArrayOf(504, 279, 216)[rows - 1] else intArrayOf(746, 519, 480)[rows - 1]
    val strip = page.putUi(uiBox(), 48, top, 1824, rows * pitch)
    val state = if (editing) StripPosition(editingId) else positions.getOrPut(this) { StripPosition() }
    val added = addedApp.remove(this)
    if (added != null) state.id = added
    val base = if (editing) 1510 else 110
    fun render(target: String?, request: Boolean) {
        val favorites = repo.favorites()
        val entries = favorites + TvApp("@add", "Добавить", null)
        val selected = entries.indexOfFirst { it.id == target }.takeIf { it >= 0 }
            ?: state.start.coerceIn(0, entries.lastIndex)
        if (rows > 1) state.start = selected / count * count
        else {
            if (selected < state.start) state.start = selected
            if (selected >= state.start + count) state.start = selected - count + 1
            state.start = state.start.coerceIn(0, (entries.size - count).coerceAtLeast(0))
        }
        val first = state.start
        val visible = entries.drop(first).take(count)
        strip.removeAllViews()
        visible.forEachIndexed { column, app ->
            val add = app.id == "@add"
            val index = first + column
            val key = if (add) (if (editing) 1507 else 107) else base + column
            val tile = launchTile(app, key, size, step)
            strip.putUi(tile, (column % columns) * step, (column / columns) * pitch,
                step, size + if (size <= 135) 52 else 73)
            tile.isFocusedByDefault = index == selected
            if (added == app.id && !request) tile.post { if (tile.isAttachedToWindow) tile.requestFocus() }
            if (editing && column < columns) tile.nextFocusUpId = 1500
            tile.whenFocused { state.id = app.id }
            if (add) {
                tile.setOnLongClickListener(null)
                tile.isLongClickable = false
                tile.setOnClickListener { openCatalogForAdding() }
            } else if (editing) {
                tile.contentDescription = app.label + ". OK — выбрать или закрепить. Удерживайте OK, чтобы убрать из избранного"
                tile.setOnLongClickListener {
                    repo.removeDraft(app.id)
                    editingId = ""
                    val remaining = repo.favorites()
                    render(remaining.getOrNull(index.coerceAtMost(remaining.lastIndex))?.id, true)
                    true
                }
                tile.setOnClickListener {
                    editingId = if (editingId == app.id) "" else app.id
                    render(app.id, true)
                }
                if (editingId == app.id) {
                    for (left in listOf(true, false)) {
                        if (left && index == 0 || !left && index == favorites.lastIndex) continue
                        val x = if (left) (step - size) / 2 - 33 else (step + size) / 2 - 3
                        tile.putUi(uiIcon(if (left) "left" else "right", 35, accent()), x, size / 2, 35, 35)
                    }
                } else {
                    val badge = tile.putUi(uiBox().apply { background = glass(23) },
                        (step + size) / 2 - 28, -1, 44, 44)
                    badge.putUi(uiIcon("minus", 27), 8, 8, 27, 27)
                }
            }
            tile.setOnKeyListener { _, code, event ->
                if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                val moving = editing && editingId == app.id && !add
                if (!moving && rows > 1 && code == KeyEvent.KEYCODE_DPAD_DOWN) {
                    val nextRow = (column / columns + 1) * columns
                    if (nextRow < visible.size) {
                        strip.getChildAt(minOf(column + columns, visible.lastIndex)).requestFocus()
                    } else if (first + count < entries.size) {
                        render(entries[minOf(first + count + column % columns, entries.lastIndex)].id, true)
                    }
                    return@setOnKeyListener true
                }
                if (!moving && rows > 1 && code == KeyEvent.KEYCODE_DPAD_UP && column >= columns) {
                    strip.getChildAt(column - columns).requestFocus()
                    return@setOnKeyListener true
                }
                val delta = when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> -1
                    KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                    KeyEvent.KEYCODE_DPAD_UP -> if (moving && rows > 1) -columns else return@setOnKeyListener false
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (moving && rows > 1) columns else return@setOnKeyListener false
                    KeyEvent.KEYCODE_PAGE_UP -> -count
                    KeyEvent.KEYCODE_PAGE_DOWN -> count
                    else -> return@setOnKeyListener false
                }
                if (moving) {
                    if (index + delta in favorites.indices) {
                        repo.move(app.id, delta)
                        render(app.id, true)
                    }
                    true
                } else if (kotlin.math.abs(delta) == count) {
                    render(entries[(index + delta).coerceIn(entries.indices)].id, true)
                    true
                } else if (column + delta !in visible.indices) {
                    entries.getOrNull(index + delta)?.let { render(it.id, true) }
                    true
                } else if (column / columns != (column + delta) / columns) {
                    strip.getChildAt(column + delta).requestFocus()
                } else false
            }
        }
        if (!editing && entries.size > count) {
            val pages = (entries.size + count - 1) / count
            val current = if (first + count >= entries.size) pages - 1 else first / count
            repeat(pages.coerceAtMost(15)) { i ->
                val color = if (i == current.coerceAtMost(14)) Color.WHITE else 0x75ffffff
                strip.putUi(View(this).apply { background = glass(8, color, color, 0) },
                    905 + i * 32 - (pages.coerceAtMost(15) - 1) * 16, rows * pitch - 7, 14, 14)
            }
        }
        if (request) strip.getChildAt(selected - first).requestFocus()
    }
    render(state.id, false)
}

fun MainActivity.homeScreen(): View {
    val page = uiPage()
    val showClock = prefs.getBoolean("clock", true)
    val brief = if (showClock) styledClock() else uiBox().apply {
        putUi(uiText("Сводка", 41, centered = true), 0, 0, 230, 92)
    }
    page.putUi(brief, 40, 14, if (showClock) 830 else 230, if (showClock) 187 else 92)
    uiButton(brief, 101) { go("brief") }
    page.putUi(uiIconButton("search", 104) { go("search") }, 1392, 57, 96, 96)
    page.putUi(uiIconButton("hdmi", 105) { inputMenu() }, 1516, 57, 96, 96)
    page.putUi(uiIconButton("controls", 102) { go("quick") }, 1640, 57, 96, 96)
    page.putUi(uiIconButton("settings", 103) { go("settings") }, 1764, 57, 96, 96)
    val rowCount = rows()
    val panelsY = intArrayOf(326, 220, 206)[rowCount - 1]
    if (prefs.getBoolean("nowbar", true)) addNowBar(page.putUi(uiBox(), 60, panelsY, 1060, 180))
    addVoKino(page.putUi(uiBox(), 1160, panelsY, 700, 180))
    val heading = intArrayOf(646, 423, 390)[rowCount - 1]
    page.putUi(uiText("Избранное", if (rowCount == 3) 44 else 55), 65, heading, 550, 76)
    val all = page.putUi(uiBox(), 1494, heading - 5, 390, 80)
    all.putUi(uiText("Все приложения", 38, centered = true), 2, 0, 329, 87)
    all.putUi(uiIcon("right", 37), 331, 25, 37, 37)
    uiButton(all, 106) { adding = false; go("apps") }
    if (prefs.getBoolean("edge", true)) {
        all.setOnLongClickListener { go("edge"); true }
        all.contentDescription = "Все приложения. Удерживайте OK, чтобы открыть боковую панель"
    }
    favoriteStrip(page)
    return page
}
