package local.oneuitv

import android.graphics.Canvas
import android.graphics.Paint
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.View
import java.util.Calendar

internal fun MainActivity.activeNetworkInfo(): NetworkCapabilities? = runCatching {
    val cm = getSystemService(ConnectivityManager::class.java)
    cm?.getNetworkCapabilities(cm.activeNetwork)
}.getOrNull()

fun MainActivity.briefScreen(): View {
    val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Доброе утро"
        in 12..17 -> "Добрый день"
        in 18..22 -> "Добрый вечер"
        else -> "Доброй ночи"
    }
    val page = uiPage()
    page.putUi(uiText(greeting, 86), 68, 23, 1450, 112)
    page.putUi(uiClock(41, "EEEE, d MMMM"), 69, 131, 1350, 60)
    if (prefs.getBoolean("clock", true)) page.putUi(uiClock(96), 1612, 21, 298, 121)
    val storage = page.putUi(uiBox().apply { background = glass(58) }, 57, 534, 954, 486)
    val disk = TvStorage(this)
    val progressColor = accent()
    storage.putUi(object : View(this) {
        private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        override fun onDraw(canvas: Canvas) {
            val r = width / 25f
            pen.strokeWidth = 2 * r
            pen.color = (progressColor and 0xffffff) or 0x55000000
            canvas.drawCircle(width / 2f, height / 2f, width / 2f - r, pen)
            pen.color = progressColor
            canvas.drawArc(r, r, width - r, height - r, -90f, disk.freeRatio * 360f, false, pen)
        }
    }, 77, 97, 296, 296)
    storage.putUi(uiIcon("storage", 116), 167, 187, 116, 116)
    storage.putUi(uiText("Память телевизора", 41), 419, 105, 524, 64)
    storage.putUi(uiText(disk.free, if (disk.free.length > 9) 77 else 95), 418, 174, 524, 132)
    storage.putUi(uiText("свободно из ${disk.total}", 40), 420, 294, 525, 72)
    uiButton(storage, 901) { go("performance") }
    storage.isFocusedByDefault = true
    val network = activeNetworkInfo()
    val connection = when {
        network == null -> "Без подключения"
        network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Подключено по Wi-Fi"
        network.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Подключено по Ethernet"
        else -> "Подключено"
    }
    val networkCard = page.putUi(uiBox().apply { background = glass(53) }, 1033, 534, 837, 214)
    networkCard.putUi(uiIcon("wifi", 114), 77, 50, 114, 114)
    networkCard.putUi(View(this).apply { setBackgroundColor(0x55ffffff) }, 258, 50, 2, 113)
    networkCard.putUi(uiText("Домашняя сеть", 43), 311, 35, 510, 74)
    val color = if (network == null) 0xff939eae.toInt() else 0xff36d286.toInt()
    networkCard.putUi(View(this).apply { background = glass(13, color, color, 0) }, 316, 126, 25, 25)
    networkCard.putUi(uiText(connection, 33), 361, 107, 462, 63)
    uiButton(networkCard, 902) { go("quick") }
    val player = page.putUi(uiBox().apply { background = glass(53) }, 1033, 769, 837, 251)
    bindMiniPlayer(player, desktop = false)
    return page
}
