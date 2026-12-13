package local.oneuitv

import android.graphics.Color
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import java.util.WeakHashMap

internal fun MainActivity.switchView(checked: Boolean, width: Int, height: Int): FrameLayout {
    val color = if (checked) accent() else 0x45495462
    return uiBox().apply {
        background = glass(height / 2, color, color, 0x38ffffff)
        val d = height - 12
        putUi(View(this@switchView).apply { background = glass(d / 2, Color.WHITE, Color.WHITE, 0) },
            if (checked) width - d - 6 else 6, 6, d, d)
    }
}

internal fun MainActivity.uiOption(title: String, key: Int, width: Int, checked: Boolean? = null,
                                  value: String = "", icon: String? = null, action: () -> Unit): FrameLayout {
    val row = uiBox()
    val h = if (icon == null) 92 else 114
    val start = if (icon == null) 16 else 150
    if (icon != null) row.putUi(uiIcon(icon, 75), 26, 19, 75, 75)
    row.putUi(uiText(title, if (icon == null) 39 else 43), start, 0,
        width - start - if (value.isEmpty()) 144 else 265, h)
    if (checked != null) {
        val size = if (icon == null) 48 else 56
        row.putUi(switchView(checked, size * 2, size), width - size * 2 - 15, (h - size) / 2, size * 2, size)
        row.stateDescription = if (checked) "Включено" else "Выключено"
    } else {
        if (value.isNotEmpty()) row.putUi(uiText(value, 37).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }, width - 260, 0, 204, h)
        row.putUi(uiIcon("right", 40), width - 52, (h - 40) / 2, 40, 40)
    }
    row.contentDescription = if (value.isEmpty()) title else "$title, $value"
    uiButton(row, key, action)
    return row
}

internal fun MainActivity.separator(parent: FrameLayout, x: Int, y: Int, width: Int) {
    parent.putUi(View(this).apply { setBackgroundColor(0x35ffffff) }, x, y, width, 2)
}

private val categoryByActivity = WeakHashMap<MainActivity, Int>()

private fun MainActivity.homePreview(): FrameLayout {
    val preview = uiBox().apply {
        background = glass(38)
        clipToOutline = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    preview.addView(RibbonView(this, wallpaperKey()), -1, -1)
    if (prefs.getBoolean("clock", true)) {
        preview.putUi(uiClock(51), 70, 5, 245, 60)
        preview.putUi(uiClock(19, "EEEE, d MMMM"), 71, 58, 510, 28)
    }
    listOf("search", "hdmi", "controls", "settings").forEachIndexed { index, icon ->
        val item = preview.putUi(uiBox().apply { background = glass(25) }, 760 + index * 64, 18, 49, 49)
        item.putUi(uiIcon(icon, 27), 11, 11, 27, 27)
    }
    preview.putUi(uiText("Избранное", 26), 70, 188, 520, 40)
    preview.putUi(uiText("Все приложения ›", 20), 805, 190, 217, 38)
    val favorites = repo.favorites().take(7)
    val size = intArrayOf(72, 84, 96)[prefs.getInt("iconSize", 1).coerceIn(0, 2)]
    for (i in 0..favorites.size) {
        val app = favorites.getOrNull(i)
        val tile = if (app != null) appIcon(app, size) else uiBox().apply {
            background = glass(22)
            putUi(uiIcon("plus", 42), (size - 42) / 2, (size - 42) / 2, 42, 42)
        }
        preview.putUi(tile, 115 + i * 115 - size / 2, 276 - size / 2, size, size)
        if (prefs.getBoolean("labels", true)) preview.putUi(
            uiText(app?.label ?: "Добавить", 17, centered = true), 60 + i * 115, 324, 110, 31)
    }
    return preview
}

fun MainActivity.settingsScreen(): View {
    val page = uiPage("Настройки")
    val nav = page.putUi(uiBox().apply { background = glass(50) }, 51, 158, 657, 850)
    val panel = page.putUi(uiBox().apply { background = glass(50) }, 733, 158, 1138, 850)
    panel.putUi(homePreview(), 54, 37, 1034, 385)
    val rows = panel.putUi(uiBox(), 49, 450, 1040, 380)
    val categories = listOf("Главный экран" to "home", "Изображение" to "image", "Звук" to "sound",
        "Подключения" to "wifi", "Быстродействие" to "performance", "Система" to "settings",
        "Оформление" to "image")
    val buttons = mutableListOf<FrameLayout>()
    var active = categoryByActivity[this] ?: 0
    fun show(category: Int) {
        categoryByActivity[this] = category
        active = category
        rows.removeAllViews()
        buttons.forEachIndexed { index, view ->
            view.background = if (index == category) glass(43, 0x26ffffff, 0x12ffffff) else null
        }
        var count = 0
        fun option(title: String, pref: String? = null, action: () -> Unit = {}) {
            val position = count++
            val checked = pref?.let { prefs.getBoolean(it, true) }
            val key = 550 + category * 10 + position
            val row = uiOption(title, key, 1040, checked) {
                if (pref != null) {
                    prefs.edit().putBoolean(pref, checked != true).apply()
                    refresh()
                } else action()
            }
            row.nextFocusLeftId = 510 + category
            if (position > 0) separator(rows, 5, position * 93, 1030)
            rows.putUi(row, 0, position * 93, 1040, 92)
        }
        when (category) {
            0 -> {
                option("Избранные приложения") { editingId = ""; go("editor") }
                option("Показывать часы", "clock")
                option("Подписи значков", "labels")
                option("Скрытые приложения") { go("hidden") }
            }
            1 -> {
                option("Персонализация") { go("themes") }
                option("Изображение и яркость ТВ") { settings(Settings.ACTION_DISPLAY_SETTINGS) }
                option("Быстрые настройки") { go("quick") }
                option("Часы, ряды и заставка") { go("personal") }
            }
            2 -> {
                option("Музыка") { go("music") }
                option("Панель воспроизведения", "nowbar")
                option("Настройки звука ТВ") { settings(Settings.ACTION_SOUND_SETTINGS) }
            }
            3 -> {
                option("Wi-Fi") { settings(Settings.ACTION_WIFI_SETTINGS) }
                option("Bluetooth") { settings(Settings.ACTION_BLUETOOTH_SETTINGS) }
                option("Источники сигнала") { inputMenu() }
            }
            4 -> {
                option("Быстродействие") { go("performance") }
                option("Приложения") { settings(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS) }
                option("Сводка") { go("brief") }
                option("Обслуживание ТВ") { go("care") }
            }
            5 -> {
                option("Управление с пульта") { go("remote") }
                option("Рабочий стол") { go("desktop") }
                option("Открыть боковую панель") { go("edge") }
                option("Боковая панель", "edge")
            }
            else -> {
                option("Часы, ряды и заставка") { go("personal") }
                option("Расписание и таймер") { go("schedule") }
                option("Запустить заставку") { go("ambient") }
                option("Настройки Android TV") { settings(Settings.ACTION_SETTINGS) }
            }
        }
        buttons[category].nextFocusRightId = rows.getChildAt(0).id
    }
    categories.forEachIndexed { index, (label, icon) ->
        val row = nav.putUi(uiBox(), 25, 29 + index * 113, 611, 111)
        buttons.add(row)
        row.putUi(uiIcon(icon, 72), 43, 20, 72, 72)
        row.putUi(uiText(label, 43), 161, 0, 445, 111)
        uiButton(row, 510 + index) {
            if (index != active) show(index)
            rows.getChildAt(0).requestFocus()
        }
        val highlight = row.onFocusChangeListener
        row.setOnFocusChangeListener { v, focused ->
            highlight?.onFocusChange(v, focused)
            if (focused && index != active) show(index)
        }
        if (index == active) row.isFocusedByDefault = true
    }
    show(active)
    return page
}

fun MainActivity.themesScreen(): View {
    val page = uiPage("Персонализация")
    val selected = when (prefs.getString("theme", "dusk")) {
        "graphite" -> "graphite"
        "north", "dawn" -> "north"
        else -> "dusk"
    }
    val themes = listOf("dusk" to "Сумерки", "north" to "Север", "graphite" to "Графит")
    themes.forEachIndexed { index, (key, title) ->
        val x = 70 + 603 * index
        val card = page.putUi(uiBox().apply {
            background = glass(48)
            clipToOutline = true
            contentDescription = title
        }, x, 300, 576, 287)
        card.addView(RibbonView(this, key), -1, -1)
        page.putUi(uiText(title, 40, centered = true), x, 592, 576, 60)
        if (selected == key) {
            val badge = card.putUi(uiBox().apply { background = glass(24, accent(), accent(), 0) }, 498, 23, 46, 46)
            badge.putUi(uiIcon("check", 32, Color.BLACK), 7, 7, 32, 32)
            card.isFocusedByDefault = true
            card.stateDescription = "Выбрано"
        }
        uiButton(card, 1100 + index) {
            prefs.edit().putString("theme", key).putLong("wallpaperAt", System.currentTimeMillis()).apply()
            refresh()
        }
    }
    val palette = page.putUi(uiBox().apply { background = glass(52) }, 56, 684, 1808, 338)
    palette.putUi(uiText("Цвет акцента", 44), 64, 5, 770, 170)
    uiAccents.forEachIndexed { index, color ->
        val pick = palette.putUi(uiBox(), 1002 + index * 148, 41, 106, 106)
        pick.contentDescription = listOf("Мятный", "Голубой", "Сиреневый", "Персиковый", "Серебристый")[index]
        pick.background = glass(54, color, color)
        if (color == accent()) {
            pick.putUi(uiIcon("check", 57, Color.BLACK), 25, 25, 57, 57)
            pick.stateDescription = "Выбрано"
        }
        uiButton(pick, 1110 + index) {
            prefs.edit().putInt("accent", color).apply()
            refresh()
        }
    }
    separator(palette, 58, 178, 1694)
    palette.putUi(uiText("Размер значков", 44), 64, 182, 700, 140)
    val sizes = palette.putUi(uiBox().apply { background = glass(43) }, 790, 212, 966, 82)
    val selectedSize = prefs.getInt("iconSize", 1)
    listOf("Мелкие", "Средние", "Крупные").forEachIndexed { index, label ->
        val item = sizes.putUi(uiText(label, 37, centered = true), 322 * index, 0, 322, 82)
        if (index == selectedSize) {
            item.background = glass(43, (accent() and 0xffffff) or 0x60000000, 0x26ffffff, accent())
            item.stateDescription = "Выбрано"
        }
        uiButton(item, 1120 + index) {
            prefs.edit().putInt("iconSize", index).apply()
            refresh()
        }
    }
    return page
}

private val wallpaperTimes = linkedMapOf(0 to "Выкл.", 15 to "15 мин", 30 to "30 мин",
    60 to "1 ч", 360 to "6 ч", 1440 to "Сутки", -1 to "При запуске")

internal fun MainActivity.personalScreen(): View {
    val page = uiPage("Часы, ряды и заставка")
    val left = page.putUi(uiBox().apply { background = glass(59) }, 63, 180, 875, 840)
    val right = page.putUi(uiBox().apply { background = glass(59) }, 981, 180, 875, 840)
    val preview = left.putUi(uiBox().apply { background = glass(43); clipToOutline = true }, 26, 24, 823, 254)
    preview.addView(RibbonView(this, wallpaperKey()), -1, -1)
    preview.putUi(styledClock(), 22, 33, 780, 187)
    right.putUi(uiText("Интерьерный режим", 47, true), 49, 18, 760, 83)
    fun item(index: Int, title: String, value: String, action: () -> Unit): FrameLayout {
        val panel = if (index < 4) left else right
        val y = if (index < 4) 302 + 111 * index else 116 + 111 * (index - 4)
        val row = panel.putUi(uiBox(), 27, y, 821, 106)
        row.putUi(uiText(title, 37), 23, 0, 490, 106)
        row.putUi(uiText(value, 34).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setTextColor(accent())
        }, 517, 0, 276, 106)
        row.contentDescription = "$title, $value"
        uiButton(row, 19200 + index, action)
        return row
    }
    fun cycle(index: Int, title: String, key: String, default: Int, values: List<Int>,
              label: (Int) -> String) {
        val position = values.indexOf(prefs.getInt(key, default)).coerceAtLeast(0)
        fun advance(delta: Int) {
            val value = values[(position + delta + values.size) % values.size]
            val changes = prefs.edit().putInt(key, value)
            if (key == "wallpaperMinutes") changes.putLong("wallpaperAt", System.currentTimeMillis())
            if (key == "clockStyle") changes.putBoolean("clock", true)
            changes.apply()
            refresh()
        }
        val row = item(index, title, label(values[position])) { advance(1) }
        row.setOnKeyListener { _, code, event ->
            val delta = when (code) {
                android.view.KeyEvent.KEYCODE_PAGE_UP -> -1
                android.view.KeyEvent.KEYCODE_PAGE_DOWN -> 1
                else -> return@setOnKeyListener false
            }
            if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) advance(delta)
            true
        }
    }
    cycle(0, "Стиль часов", "clockStyle", 0, clockNames.indices.toList()) { clockNames[it] }
    cycle(1, "Рядов приложений", "homeRows", 1, listOf(1, 2, 3)) { it.toString() }
    cycle(2, "Смена обоев", "wallpaperMinutes", 0, wallpaperTimes.keys.toList()) { wallpaperTimes.getValue(it) }
    cycle(3, "Прозрачность", "glassOpacity", 100, listOf(100, 90, 80, 70, 60, 50, 40)) { "${100-it}%" }
    left.putUi(uiText("OK меняет значение, стрелки выбирают пункт", 29).apply { alpha = .78f },
        47, 752, 785, 52)
    val count = prefs.getStringSet("ambientPhotos", emptySet()).orEmpty().size
    cycle(4, "Содержание", "ambientMode", 1, (0..(if (count > 0) 3 else 2)).toList()) { ambientModes[it] }
    cycle(5, "При бездействии", "ambientMinutes", 0, listOf(0, 5, 10, 15, 30, 60)) {
        if (it == 0) "Выкл." else "$it мин"
    }
    cycle(6, "Яркость заставки", "ambientBrightness", 75, listOf(25, 50, 75, 100)) { "$it%" }
    item(7, "Выбрать фотографии", if (count > 0) "$count из 24" else "До 24") { pickAmbientPhotos() }
    item(8, "Запустить заставку", "Открыть") { go("ambient") }
    if (count > 0) item(9, "Очистить выбор фото", "Забыть") { saveAlbum(emptySet()) }
    return page
}
