package local.oneuitv

import android.view.View

fun MainActivity.remoteScreen(): View {
    val page = uiPage("Управление с пульта")
    val ring = page.putUi(uiBox().apply { background = glass(220) }, 345, 215, 384, 384)
    listOf("⌃", "‹", "›", "⌄").forEachIndexed { i, label ->
        ring.putUi(uiText(label, 75, true, true), listOf(142, 1, 283, 142)[i],
            listOf(11, 142, 142, 266)[i], 100, 100)
    }
    ring.putUi(uiText("OK", 47, true, true).apply { background = glass(90, 0x5545a08c, 0x451c4556, accent()) }, 115, 115, 154, 154)
    val help = page.putUi(uiBox().apply { background = glass(73) }, 1020, 245, 850, 661)
    listOf(Triple("↔", "Стрелки", "Перемещение"), Triple("OK", "OK", "Открыть"),
        Triple("OK", "Удерживать OK", "Меню"), Triple("↩", "Назад", "Вернуться"))
        .forEachIndexed { i, row ->
            val y = 44 + i * 149
            help.putUi(uiText(row.first, 44, true, true).apply { background = glass(48) }, 55, y, 122, 98)
            help.putUi(uiText(row.second, 38), 191, y, 302, 98)
            help.putUi(uiText(row.third, 35).apply { gravity = android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL },
                494, y, 310, 98)
            if (i < 3) help.putUi(View(this).apply { setBackgroundColor(0x33ffffff) }, 54, y + 122, 742, 2)
        }
    val apps = repo.favorites().take(3)
    if (apps.isEmpty()) {
        val open = page.putUi(uiText("Все приложения", 42, centered = true).apply { background = glass(54) }, 235, 706, 604, 112)
        uiButton(open, 310) { go("apps") }
        open.isFocusedByDefault = true
    }
    apps.forEachIndexed { index, app ->
        val tile = launchTile(app, 310 + index, 246, 297)
        page.putUi(tile, 97 + (3 - apps.size) * 150 + 300 * index, 645, 297, 328)
        if (index == apps.size / 2) tile.isFocusedByDefault = true
    }
    return page
}
