package local.oneuitv

import android.app.Dialog
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.Settings
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.EditText

private data class TileAction(val id: Int, val icon: String, val name: String, val run: () -> Unit)

private fun MainActivity.actionPopup(app: TvApp, actions: List<TileAction>) {
    if (actions.isEmpty()) return
    val focused = window.decorView.findFocus()
    val anchor = IntArray(2)
    focused?.getLocationOnScreen(anchor)
    val width = 680
    val height = 152 + actions.size.coerceAtMost(6) * 92
    val dialog = Dialog(this, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val page = uiBox()
    val clickAway = View(this).apply {
        setOnClickListener { dialog.dismiss() }
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    page.addView(clickAway, -1, -1)
    val scale = px(1920) / 1920f
    val anchorX = (anchor[0] / scale).toInt()
    val anchorWidth = ((focused?.width ?: 0) / scale).toInt()
    val x = if (anchorX + anchorWidth + width + 60 < 1920) anchorX + anchorWidth + 26
            else (anchorX - width - 26).coerceIn(44, 1920 - width - 44)
    val y = ((anchor[1] / scale).toInt() - height + 131).coerceIn(51, 1029 - height)
    val card = page.putUi(uiBox().apply {
        background = glass(60, 0xf1434e60.toInt(), 0xf5181d27.toInt())
        // The launcher underneath is already shaded. Tint only the floating card.
        foregroundGravity = Gravity.FILL
        foreground = GradientDrawable().apply {
            cornerRadius = px(60).toFloat()
            setColor(launcherShadeColor())
        }
        isClickable = true
        isFocusable = false
    }, x, y, width, height)
    card.putUi(appIcon(app, 72), 53, 38, 72, 72)
    card.putUi(uiText(app.label, 54), 156, 24, 497, 95)
    val scroll = card.putUi(ScrollView(this).apply {
        isFocusable = false
        isVerticalScrollBarEnabled = actions.size > 6
        overScrollMode = View.OVER_SCROLL_NEVER
    }, 22, 139, width - 44, height - 152)
    val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    scroll.addView(rows, -1, -2)
    actions.forEachIndexed { index, item ->
        val row = uiBox()
        rows.addView(row, -1, px(92))
        val icon = row.putUi(uiIcon(item.icon, 47), 39, 23, 47, 47)
        val selected = row.putUi(uiIcon(item.icon, 47, 0xff0f2022.toInt()), 39, 23, 47, 47)
        selected.visibility = View.INVISIBLE
        val title = row.putUi(uiText(item.name, 39), 128, 0, 488, 92)
        row.id = item.id
        row.isFocusable = true
        row.isFocusedByDefault = index == 0
        row.setDefaultFocusHighlightEnabled(false)
        row.contentDescription = item.name
        row.setOnClickListener {
            dialog.dismiss()
            item.run()
        }
        row.setOnFocusChangeListener { _, active ->
            row.background = if (active) glass(46, accent(), accent(), 0) else null
            icon.visibility = if (active) View.INVISIBLE else View.VISIBLE
            selected.visibility = if (active) View.VISIBLE else View.INVISIBLE
            title.setTextColor(if (active) 0xff102024.toInt() else Color.WHITE)
        }
    }
    dialog.setContentView(page)
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setGravity(Gravity.TOP or Gravity.START)
        addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        setDimAmount(.28f)
        setLayout(-1, -1)
    }
    dialog.show()
    rows.getChildAt(0).requestFocus()
}

internal fun MainActivity.appDetails(app: TvApp, cache: Boolean = false) {
    val detail = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.id, null))
    runCatching {
        startActivity(detail)
        if (cache) message("Выберите «Очистить кеш» в сведениях о приложении")
    }.onFailure { message("Сведения о приложении недоступны") }
}

private fun MainActivity.renameApp(app: TvApp) {
    val field = EditText(this).apply {
        setSingleLine()
        filters = arrayOf(InputFilter.LengthFilter(40))
        setText(app.label)
        setSelectAllOnFocus(true)
    }
    val dialog = AlertDialog.Builder(this)
        .setTitle("Название в лаунчере")
        .setView(field)
        .setNegativeButton("Отмена", null)
        .setNeutralButton("Исходное") { _, _ -> repo.rename(app, ""); refresh() }
        .setPositiveButton("Сохранить") { _, _ -> repo.rename(app, field.text.toString()); refresh() }
        .create()
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    dialog.show()
    field.requestFocus()
}

private fun MainActivity.removable(app: TvApp): Boolean {
    if (app.id == packageName || app.id.startsWith("@")) return false
    val systemFlags = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
    return runCatching { packageManager.getApplicationInfo(app.id, 0).flags and systemFlags == 0 }
        .getOrDefault(false)
}

fun MainActivity.showTileMenu(app: TvApp) {
    val items = mutableListOf<TileAction>()
    val folder = app.id.startsWith("@folder")
    val pinned = repo.isPinned(app.id)
    items += TileAction(1400, if (folder) "folder" else "play", "Открыть") { launch(app) }
    if (repo.favorites().any { it.id == app.id }) {
        items += TileAction(1401, "move", "Переместить") {
            editingId = app.id
            go("editor")
        }
    }
    items += TileAction(1406, "edit", "Переименовать") { renameApp(app) }
    if (folder) {
        items += TileAction(1402, "folder", "Расформировать") { repo.dissolve(app.id); refresh() }
    } else {
        items += TileAction(1402, if (pinned) "minus" else "plus",
            if (pinned) "Убрать из избранного" else "В избранное") {
            repo.togglePin(app)
            refresh()
        }
        val folders = repo.favorites().filter { it.id.startsWith("@folder") }
        val inFolder = folders.flatMap { repo.folder(it.id) }.map { it.id }.toSet()
        if (app.id !in inFolder && folders.isNotEmpty()) {
            items += TileAction(1409, "folder", "Добавить в папку") {
                actionPopup(app, folders.mapIndexed { i, other ->
                    TileAction(14600 + i, "folder", other.label) {
                        if (repo.addToFolder(app, other.id)) refresh()
                        else message("Приложение уже находится в папке")
                    }
                })
            }
        }
        if (app.id !in inFolder) items += TileAction(1403, "folder", "Создать папку") {
            val others = repo.apps().filter { it.id != app.id && it.id !in inFolder }
            if (others.isEmpty()) message("Для папки нужно второе приложение")
            else actionPopup(app, others.mapIndexed { i, other ->
                TileAction(14500 + i, "plus", other.label) { repo.createFolder(app, other); refresh() }
            })
        }
        items += TileAction(1404, "eye", "Скрыть") {
            repo.hide(app)
            refresh()
            message("Вернуть приложение можно в настройках главного экрана")
        }
        items += TileAction(1405, "info", "О приложении") { appDetails(app) }
        items += TileAction(1407, "storage", "К очистке кеша") { appDetails(app, cache = true) }
        if (removable(app)) items += TileAction(1408, "minus", "Удалить приложение…") {
            if (removable(app)) {
                val request = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.id, null))
                runCatching { startActivity(request) }
                    .onFailure { message("Удаление недоступно на этом ТВ") }
            }
        }
    }
    actionPopup(app, items)
}
