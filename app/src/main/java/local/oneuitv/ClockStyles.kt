package local.oneuitv

import android.graphics.Color
import android.graphics.Typeface
import android.widget.FrameLayout

internal val clockNames = listOf("Классика", "Минимализм", "Цифровые", "Две строки", "Стекло")

internal fun MainActivity.styledClock(): FrameLayout = uiBox().apply {
    val style = prefs.getInt("clockStyle", 0).coerceIn(clockNames.indices)
    if (style == 3) {
        putUi(uiClock(83, "HH").apply { typeface = Typeface.DEFAULT_BOLD }, 20, 0, 164, 92)
        putUi(uiClock(83, "mm").apply { setTextColor(accent()) }, 20, 86, 164, 92)
        putUi(uiClock(42, "EEEE"), 181, 30, 620, 58)
        putUi(uiClock(37, "d MMMM"), 181, 88, 620, 58)
    } else {
        if (style == 4) background = glass(51, 0x794f697d, 0xb5112435.toInt(), 0x83ffffff.toInt())
        val x = if (style == 4) 39 else 20
        putUi(uiClock(if (style == 1) 102 else 115).apply {
            when (style) {
                1 -> typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
                2 -> typeface = Typeface.create("monospace", Typeface.BOLD)
                4 -> setTextColor(accent())
            }
        }, x, 0, 650, 129)
        putUi(uiClock(if (style == 1) 32 else 40, "EEEE, d MMMM").apply {
            setTextColor(if (style == 1) 0xdfffffff.toInt() else Color.WHITE)
        }, x + 2, 125, 758, 54)
    }
}
