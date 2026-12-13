package local.oneuitv

import android.view.View

fun MainActivity.editorScreen(): View {
    val page = uiPage()
    page.putUi(uiText("Редактор главного экрана", 55), 63, 53, 1370, 87)
    val done = page.putUi(uiBox().apply { background = glass(48) }, 1570, 55, 295, 89)
    done.putUi(uiIcon("check", 47), 36, 21, 47, 47)
    done.putUi(uiText("Готово", 40), 106, 0, 175, 89)
    uiButton(done, 1500) {
        repo.commitMoves()
        editingId = ""
        back()
    }
    favoriteStrip(page, editing = true)
    val tips = page.putUi(uiBox().apply { background = glass(58) }, 280, 899, 1360, 103)
    val arrows = if (prefs.getInt("homeRows", 1) > 1) "← ↑ ↓ →" else "←  →"
    tips.putUi(uiText("$arrows   Переместить", 34, centered = true), 18, 0, 447, 103)
    tips.putUi(uiText("OK   Закрепить", 38, centered = true), 464, 0, 393, 103)
    tips.putUi(uiText("Назад   Отменить", 38, centered = true), 864, 0, 477, 103)
    page.putUi(uiText("Удерживайте OK, чтобы убрать из избранного", 29, centered = true)
        .apply { alpha = .84f }, 320, 811, 1280, 66)
    done.contentDescription = "Сохранить порядок избранного"
    return page
}
