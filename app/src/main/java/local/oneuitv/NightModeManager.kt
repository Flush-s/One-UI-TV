package local.oneuitv

import android.view.KeyEvent
import android.view.View
import java.time.LocalTime
import java.util.Locale

internal fun inNightRange(minute: Int, start: Int, end: Int): Boolean =
    if (start > end) minute >= start || minute < end else minute in start until end

internal fun MainActivity.nightPeriod(now: LocalTime = LocalTime.now()) =
    inNightRange(now.hour * 60 + now.minute, prefs.getInt("nightStart", 1320), prefs.getInt("nightEnd", 420))

// Preserve a manual override until the next boundary, including across relaunch.
internal fun MainActivity.syncNight(force: Boolean = false): Boolean {
    if (!prefs.getBoolean("schedule", false)) return false
    val current = nightPeriod()
    val edge = if (current) prefs.getInt("nightStart", 1320) else prefs.getInt("nightEnd", 420)
    val today = java.time.LocalDate.now()
    val date = if (LocalTime.now().toSecondOfDay() / 60 < edge) today.minusDays(1) else today
    val period = date.toEpochDay() * 1440 + edge
    if (!force && prefs.getLong("scheduleEdge", -1L) == period) return false
    val changed = prefs.getBoolean("night", false) != current
    prefs.edit().putLong("scheduleEdge", period).putBoolean("night", current).apply()
    return changed
}

internal fun MainActivity.scheduleScreen(): View {
    val page = uiPage("Ночной режим")
    val box = page.putUi(uiBox().apply { background = glass(52) }, 60, 170, 1050, 800)
    val on = prefs.getBoolean("schedule", false)
    fun redraw() {
        applyPanelBrightness(true)
        refresh()
    }
    fun row(index: Int, title: String, value: String = "", checked: Boolean? = null, action: () -> Unit): View {
        val item = uiOption(title, 16200 + index, 958, checked, value, action = action)
        box.putUi(item, 46, 39 + 121 * index, 958, 92)
        return item
    }
    row(0, "По расписанию", checked = on) {
        prefs.edit().putBoolean("schedule", !on).apply()
        syncNight(true)
        redraw()
    }.isFocusedByDefault = true
    val start = prefs.getInt("nightStart", 1320)
    val end = prefs.getInt("nightEnd", 420)
    fun timeRow(i: Int, label: String, key: String, minutes: Int, other: Int) {
        fun adjust(delta: Int) {
            var next = Math.floorMod(minutes + delta, 1440)
            if (next == other) next = Math.floorMod(next + delta, 1440)
            prefs.edit().putInt(key, next).apply()
            syncNight(true)
            redraw()
        }
        row(i, label, String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)) {
            adjust(15)
        }.setOnKeyListener { _, code, event ->
            val dir = when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> -1
                KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                else -> return@setOnKeyListener false
            }
            if (event.action == KeyEvent.ACTION_DOWN) adjust(dir * 15)
            true
        }
    }
    timeRow(1, "Начало", "nightStart", start, end)
    timeRow(2, "Окончание", "nightEnd", end, start)
    val themes = listOf("", "graphite", "north", "dusk")
    val choice = themes.indexOf(prefs.getString("nightTheme", "")).coerceAtLeast(0)
    row(3, "Ночные обои", listOf("Обычные", "Графит", "Сияние", "Сумерки")[choice]) {
        val next = themes[(choice + 1) % themes.size]
        prefs.edit().apply { if (next.isEmpty()) remove("nightTheme") else putString("nightTheme", next) }.apply()
        refresh()
    }
    val dim = prefs.getBoolean("idleDim", false)
    row(4, "Приглушать через 2 минуты", checked = dim) {
        prefs.edit().putBoolean("idleDim", !dim).apply()
        refresh()
    }
    row(5, "Таймер сна", timerText().ifEmpty { "Выкл." }) { go("timer") }
    val help = page.putUi(uiBox().apply { background = glass(52) }, 1154, 170, 704, 670)
    help.putUi(uiIcon("moon", 108, accent()), 50, 42, 108, 108)
    help.putUi(uiText(if (prefs.getBoolean("night", false)) "Ночь" else "День", 56, true), 185, 49, 467, 95)
    listOf("Стрелки ← → меняют время", "с шагом в 15 минут.", "", "Яркость дня и ночи меняется",
        "в панели управления.", "", "Ручной выбор действует", "до следующей смены режима.").forEachIndexed { i, line ->
        help.putUi(uiText(line, 34), 52, 181 + 55 * i, 616, 52)
    }
    return page
}
