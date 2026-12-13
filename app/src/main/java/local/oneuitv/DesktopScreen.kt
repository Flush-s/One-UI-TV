package local.oneuitv

import android.app.AlertDialog
import android.net.NetworkCapabilities
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView

fun MainActivity.desktopScreen(): View {
    val page = uiPage()
    val gallery = page.putUi(uiBox().apply { background = glass(45) }, 215, 149, 862, 671)
    val player = page.putUi(uiBox().apply { background = glass(45) }, 1031, 96, 677, 762)
    val dock = page.putUi(uiBox().apply { background = glass(44) }, 36, 941, 1848, 109)
    val pictures = intArrayOf(R.drawable.photo1, R.drawable.photo2, R.drawable.photo3,
        R.drawable.photo4, R.drawable.photo5, R.drawable.photo6)
    val labels = listOf("Северное сияние", "Лавандовое поле", "Дюны", "Бухта", "Лес", "Водопад")
    fun photo(index: Int) {
        val picture = ImageView(this).apply {
            setImageResource(pictures[index])
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            contentDescription = labels[index]
        }
        AlertDialog.Builder(this).setTitle(labels[index]).setView(picture)
            .setPositiveButton("Закрыть", null).show()
    }
    fun activate(window: FrameLayout, id: Int) {
        window.visibility = View.VISIBLE
        window.bringToFront()
        window.findViewById<View>(id)?.requestFocus()
    }
    fun header(window: FrameLayout, width: Int, title: String, key: Int, dockId: Int, expand: () -> Unit) {
        window.putUi(uiText(title, 46), 56, 13, width - 290, 98)
        listOf("minus" to "Свернуть", "maximize" to "Развернуть", "close" to "Закрыть")
            .forEachIndexed { index, (icon, name) ->
                val item = window.putUi(uiBox().apply { background = glass(28) }, width - 227 + index * 69, 34, 54, 54)
                item.putUi(uiIcon(icon, 31), 12, 12, 31, 31)
                item.contentDescription = "$name. $title"
                uiButton(item, key + index) {
                    if (index == 1) expand() else {
                        dock.findViewById<View>(dockId)?.requestFocus()
                        window.visibility = if (index == 0) View.INVISIBLE else View.GONE
                    }
                }
            }
    }
    header(gallery, 862, "Галерея", 1230, 1214) {
        AlertDialog.Builder(this).setTitle("Галерея")
            .setItems(labels.toTypedArray()) { _, i -> photo(i) }.show()
    }
    pictures.forEachIndexed { i, image ->
        val tile = gallery.putUi(ImageView(this).apply {
            background = glass(30)
            clipToOutline = true
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(image)
            contentDescription = labels[i]
        }, 42 + (i % 3) * 267, 126 + (i / 3) * 262, 248, 242)
        uiButton(tile, if (i == 0) 1201 else 1240 + i) { photo(i) }
    }
    header(player, 677, "Музыка", 1233, 1212) { go("music") }
    bindMiniPlayer(player, desktop = true)
    player.findViewById<View>(1202)?.isFocusedByDefault = true
    fun dockButton(id: Int, x: Int, name: String, icon: String, action: () -> Unit) {
        val item = dock.putUi(uiBox().apply { background = glass(27) }, x, 12, 84, 84)
        item.putUi(uiIcon(icon, 50), 17, 17, 50, 50)
        item.contentDescription = name
        uiButton(item, id, action)
    }
    dockButton(1210, 30, "Приложения", "blur") { go("apps") }
    val favorites = repo.favorites().take(3)
    val first = (1848 - (favorites.size + 3) * 115 + 31) / 2
    favorites.forEachIndexed { i, app ->
        val button = dock.putUi(appIcon(app, 84), first + i * 115, 12, 84, 84)
        button.contentDescription = app.label
        uiButton(button, 1250 + i) { launch(app) }
    }
    val x = first + favorites.size * 115
    dockButton(1212, x, "Музыка", "music") { activate(player, 1202) }
    dockButton(1214, x + 115, "Галерея", "image") { activate(gallery, 1201) }
    dockButton(1213, x + 230, "Настройки", "settings") { go("settings") }
    val network = activeNetworkInfo()
    val status = dock.putUi(uiBox(), 1609, 10, 222, 90)
    status.putUi(uiIcon("wifi", 51).apply {
        alpha = if (network?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) 1f else .4f
    }, 11, 19, 51, 51)
    if (prefs.getBoolean("clock", true)) status.putUi(uiClock(41), 90, 0, 132, 90)
    status.contentDescription = "Сводка"
    uiButton(status, 1215) { go("brief") }
    dockButton(1211, 141, "Персонализация", "moon") { go("themes") }
    return page
}
