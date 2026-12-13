package local.oneuitv

import android.graphics.Color
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.media.session.PlaybackState
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import kotlin.math.roundToInt
import kotlin.math.sqrt

private fun MainActivity.launcherBrightness(night: Boolean): Int =
    prefs.getInt(if (night) "nightBrightness" else "brightness", 100).coerceIn(5, 100)

internal fun MainActivity.launcherShadeColor(): Int {
    // Approximate display gamma so low slider values still leave the controls readable.
    val day = sqrt(launcherBrightness(false) / 100f)
    if (!prefs.getBoolean("night", false)) {
        return Color.argb(((1f - day) * 255).roundToInt(), 0, 0, 0)
    }
    // Scale the night range to the current day level. Switching to night must
    // never brighten an already dim launcher, even at the highest night setting.
    val transmission = .10f + .46f * day * sqrt(launcherBrightness(true) / 100f)
    return Color.argb(((1f - transmission) * 255).roundToInt(), 14, 6, 1)
}

private fun MainActivity.slider(label: String, icon: String, id: Int, read: () -> Int?,
                                adjust: (Int) -> Unit, open: () -> Unit): FrameLayout {
    val item = uiBox().apply { background = glass(46) }
    item.putUi(uiIcon(icon, 70), 40, 34, 70, 70)
    item.putUi(uiText(label, 36), 155, 12, 453, 58)
    val value = item.putUi(uiText("", 36).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL },
        610, 12, 185, 58)
    item.putUi(View(this).apply { background = glass(17, 0x45ffffff, 0x36ffffff, 0) }, 155, 79, 640, 32)
    val fill = item.putUi(View(this).apply { background = glass(17, Color.WHITE, Color.WHITE, 0) },
        155, 79, 0, 32)
    fun sync() {
        val percent = read()
        fill.layoutParams = fill.layoutParams.apply { width = px(640) * (percent ?: 0) / 100 }
        value.text = percent?.let { "$it%" } ?: "—"
        item.contentDescription = "$label ${value.text}. Регулируйте стрелками влево и вправо"
    }
    sync()
    uiButton(item, id, open)
    val highlight = item.onFocusChangeListener
    item.setOnFocusChangeListener { v, active ->
        highlight?.onFocusChange(v, active)
        if (active) sync()
    }
    item.setOnKeyListener { _, key, event ->
        val direction = when (key) {
            KeyEvent.KEYCODE_DPAD_LEFT -> -1
            KeyEvent.KEYCODE_DPAD_RIGHT -> 1
            else -> return@setOnKeyListener false
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            adjust(direction)
            sync()
        }
        true
    }
    return item
}

fun MainActivity.quickScreen(): View {
    val page = panelBackdrop()
    val panel = page.putUi(uiBox().apply {
        background = glass(62, 0xe2253546.toInt(), 0xf20b121e.toInt(), 0x48ffffff)
    }, 964, 28, 908, 1024)
    val header = panel.putUi(uiBox(), 40, 26, 830, 84)
    header.putUi(uiText("Панель управления", 50, true), 12, 0, 705, 84)
    header.putUi(uiIcon("settings", 54), 748, 12, 58, 58)
    uiButton(header, 10001) { go("settings") }
    fun chip(id: Int, x: Int, y: Int, width: Int, icon: String, label: String,
             detail: String? = null, active: Boolean = false, action: () -> Unit): FrameLayout {
        val h = if (detail == null) 104 else 132
        val tile = panel.putUi(uiBox(), x, y, width, h)
        val ink = if (active) focusInk else Color.WHITE
        tile.background = if (active) glass(38, accent(), accent(), 0x50ffffff)
            else glass(38, 0x32ffffff, 0x18ffffff, 0x26ffffff)
        tile.putUi(uiIcon(icon, 53, ink), 23, (h - 54) / 2, 54, 54)
        tile.putUi(uiText(label, if (width > 320) 35 else 32, true).apply {
            setTextColor(ink)
            setShadowLayer(0f, 0f, 0f, 0)
        }, 95, if (detail == null) 0 else 13, width - 113, if (detail == null) h else 55)
        if (detail != null) tile.putUi(uiText(detail, 27).apply {
            setTextColor(ink)
            alpha = .84f
            setShadowLayer(0f, 0f, 0f, 0)
        }, 95, 69, width - 114, 42)
        tile.contentDescription = listOfNotNull(label, detail).joinToString(", ")
        uiButton(tile, id, action)
        return tile
    }
    val network = runCatching {
        val service = requireNotNull(getSystemService(ConnectivityManager::class.java))
        service.getNetworkCapabilities(service.activeNetwork)
    }.getOrNull()
    val wifi = network?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    val wired = network?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
    val connection = when {
        wired -> "Кабель Ethernet"
        wifi && network?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true -> "Подключено"
        wifi -> "Локальная сеть"
        else -> "Нет подключения"
    }
    chip(10003, 39, 130, 405, "wifi", "Wi-Fi", connection, wifi) {
        settings(Settings.ACTION_WIFI_SETTINGS)
    }.isFocusedByDefault = true
    val device = bluetoothOutput()
    chip(10004, 464, 130, 405, "bluetooth", "Bluetooth", device ?: "Все устройства", device != null) {
        settings(Settings.ACTION_BLUETOOTH_SETTINGS)
    }
    val audio = getSystemService(AudioManager::class.java)
    val stream = AudioManager.STREAM_MUSIC
    val volume = slider("Громкость", "sound", 10020, read = {
        runCatching {
            audio?.let {
                val min = it.getStreamMinVolume(stream)
                val range = (it.getStreamMaxVolume(stream) - min).coerceAtLeast(1)
                ((it.getStreamVolume(stream) - min) * 100f / range).roundToInt().coerceIn(0, 100)
            }
        }.getOrNull()
    }, adjust = { direction ->
        val adjusted = runCatching {
            if (audio == null || audio.isVolumeFixed) false else {
                audio.adjustStreamVolume(stream, if (direction > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
                true
            }
        }.getOrDefault(false)
        if (!adjusted) message("Используйте кнопки громкости пульта")
    }) { settings(Settings.ACTION_SOUND_SETTINGS) }
    panel.putUi(volume, 39, 280, 830, 126)
    val night = prefs.getBoolean("night", false)
    val brightness = slider(if (night) "Ночная яркость" else "Яркость лаунчера", "sun", 10021,
        read = { launcherBrightness(night) },
        adjust = { direction ->
            val level = (launcherBrightness(night) + direction * 5).coerceIn(5, 100)
            prefs.edit().putInt(if (night) "nightBrightness" else "brightness", level).apply()
            applyPanelBrightness()
        }) { settings(Settings.ACTION_DISPLAY_SETTINGS) }
    brightness.setOnLongClickListener {
        prefs.edit().remove("brightness").remove("nightBrightness").putBoolean("night", false).apply()
        applyPanelBrightness(animate = true)
        message("Яркость лаунчера сброшена")
        refresh()
        true
    }
    panel.putUi(brightness, 39, 423, 830, 126)
    chip(10022, 39, 568, 262, "hdmi", "HDMI") { inputMenu() }
    chip(10023, 323, 568, 262, "image", "Обои") { nextWallpaper() }
    chip(10024, 607, 568, 262, "moon", "Ночь", active = night) {
        prefs.edit().putBoolean("night", !night).apply()
        applyPanelBrightness(true)
        refresh()
    }.apply {
        stateDescription = if (night) "Включён" else "Выключен"
        setOnLongClickListener { go("schedule"); true }
    }
    val timerTile = chip(10025, 39, 690, 405, "repeat", "Таймер сна", timerText().ifEmpty { "Выключен" }) { go("timer") }
    val timeLabel = timerTile.getChildAt(2) as android.widget.TextView
    timeLabel.repeatWhileVisible(1000) {
        val next = timerText().ifEmpty { "Выключен" }
        if (next != timeLabel.text) {
            timeLabel.text = next
            timerTile.contentDescription = "Таймер сна, $next"
        }
    }
    chip(10026, 464, 690, 405, "controls", "Расписание",
        if (prefs.getBoolean("schedule", false)) "Ночь · Авто" else "Ночь · Вручную") { go("schedule") }
    val player = media()
    val track = runCatching { player?.metadata?.description?.title?.toString() }.getOrNull()
    chip(10027, 39, 842, 520, "music", "Музыка", track ?: "Открыть плеер") { go("music") }
    val controls = listOf("prev", "play", "next").mapIndexed { i, image ->
        val item = panel.putUi(uiBox().apply { background = glass(45) }, 578 + 101 * i, 864, 89, 89)
        item.putUi(uiIcon(image, 44), 22, 22, 44, 44)
        item.contentDescription = listOf("Назад", "Пуск или пауза", "Вперёд")[i]
        uiButton(item, 10028 + i) {
            val current = media()
            if (current == null) go("music") else runCatching {
                val control = current.transportControls
                when (i) {
                    0 -> control.skipToPrevious()
                    2 -> control.skipToNext()
                    else -> if (current.playbackState?.state == PlaybackState.STATE_PLAYING)
                        control.pause() else control.play()
                }
            }.onFailure { message("Плеер недоступен") }
        }
        item
    }
    var playing = false
    controls[1].repeatWhileVisible(1500) {
        val active = runCatching { media()?.playbackState?.state == PlaybackState.STATE_PLAYING }.getOrDefault(false)
        if (active != playing) {
            playing = active
            controls[1].removeAllViews()
            controls[1].putUi(uiIcon(if (playing) "pause" else "play", 44), 22, 22, 44, 44)
        }
    }
    return page
}
