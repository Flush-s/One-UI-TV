package local.oneuitv

import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.view.InputDevice

internal fun View.repeatWhileVisible(period: Long, update: () -> Unit) {
    val task = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow) return
            if (windowVisibility == View.VISIBLE && isShown) update()
            postDelayed(this, period)
        }
    }
    addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) { v.post(task) }
        override fun onViewDetachedFromWindow(v: View) { v.removeCallbacks(task) }
    })
    if (isAttachedToWindow) post(task)
}

// A battery reading is used only when Android exposes a matching input endpoint.
internal fun MainActivity.bluetoothOutput(): String? = runCatching {
    val output = getSystemService(AudioManager::class.java)?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        ?.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER } ?: return null
    val name = output.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth"
    val level = runCatching {
        InputDevice.getDeviceIds().asSequence().mapNotNull { InputDevice.getDevice(it) }
            .firstOrNull { it.name == name }?.batteryState?.takeIf { it.isPresent }?.capacity
    }.getOrNull()
    if (level != null && level in 0f..1f) "$name · ${(level * 100).toInt()}%" else name
}.getOrNull()

private fun MainActivity.installProgress(): String? = runCatching {
    val active = packageManager.packageInstaller.allSessions.firstOrNull {
        it.isActive && it.progress in 0f..1f
    } ?: return null
    "Установка · ${(active.progress * 100).toInt()}%"
}.getOrNull()

fun MainActivity.addNowBar(root: FrameLayout) {
    if (!showingHome) return
    var device = bluetoothOutput()
    var progress = installProgress()
    var countdown = timerText()
    var controller = media()
    var tick = 0
    var last: String? = null
    val status = root.putUi(uiText("", 29, true, true), 0, 0, 1060, 56).apply {
        background = glass(28, 0xae1c2936.toInt(), 0xc509121f.toInt(), 0x35ffffff)
        visibility = View.GONE
    }
    fun notices() {
        val message = listOfNotNull(countdown.takeIf { it.isNotEmpty() }?.let { "Сон · $it" },
            progress, device?.take(28)).joinToString("     •     ")
        if (last == message) return
        val show = message.isNotEmpty()
        val animate = prefs.getInt("motionMs", 140) > 0 && android.animation.ValueAnimator.areAnimatorsEnabled()
        val wasVisible = status.visibility == View.VISIBLE
        status.animate().cancel()
        if (show) {
            status.text = message
            status.visibility = View.VISIBLE
            if (!wasVisible && animate) {
                status.alpha = 0f
                status.scaleX = .84f
                status.animate().alpha(1f).scaleX(1f).setDuration(180).start()
            } else {
                status.alpha = 1f
                status.scaleX = 1f
            }
        } else if (wasVisible && animate) {
            status.animate().alpha(0f).scaleX(.88f).setDuration(140)
                .withEndAction { status.visibility = View.GONE }.start()
        } else status.visibility = View.GONE
        last = message
    }
    notices()
    fun rebuildPlayer() {
        val focused = root.hasFocus()
        if (root.childCount > 1) root.removeViews(1, root.childCount - 1)
        controller?.let { addPlayer(root, it) }
        if (focused && !root.requestFocus()) findViewById<View>(110)?.requestFocus()
    }
    rebuildPlayer()
    root.repeatWhileVisible(1000L) {
        countdown = timerText()
        if (++tick % 4 == 0) {
            device = bluetoothOutput()
            progress = installProgress()
            val live = media()
            if (live?.sessionToken != controller?.sessionToken) {
                controller = live
                rebuildPlayer()
            }
        }
        notices()
    }
}

private fun MainActivity.addPlayer(root: FrameLayout, controller: MediaController) {
    val bar = root.putUi(uiBox(), 0, 66, 1060, 112).apply {
        background = glass(56, 0xa62d404d.toInt(), 0xc4091423.toInt(), accent())
    }
    val summary = bar.putUi(uiBox(), 16, 8, 705, 96)
    val note = summary.putUi(uiIcon("music", 62), 7, 5, 86, 86).apply { background = glass(27) }
    val artwork = summary.putUi(ImageView(this), 7, 5, 86, 86).apply {
        background = glass(27)
        clipToOutline = true
        scaleType = ImageView.ScaleType.CENTER_CROP
    }
    val title = summary.putUi(uiText("", 34, true), 114, 0, 562, 51)
    val artist = summary.putUi(uiText("", 27), 114, 48, 562, 42).apply { alpha = .8f }
    uiButton(summary, 801) { go("music") }
    fun supports(state: PlaybackState?, action: Long): Boolean {
        val mask = if (action == PlaybackState.ACTION_PLAY_PAUSE) {
            val playing = state?.state == PlaybackState.STATE_PLAYING
            action or (if (playing) PlaybackState.ACTION_PAUSE else PlaybackState.ACTION_PLAY)
        } else action
        return (state?.actions ?: 0L) and mask != 0L
    }
    fun command(id: Int, x: Int, label: String, icon: Int, action: Long): ImageView {
        val button = bar.putUi(ImageView(this), x, 15, 82, 82)
        button.background = glass(48)
        button.contentDescription = label
        button.setImageResource(icon)
        button.setColorFilter(Color.WHITE)
        val pad = px(14)
        button.setPadding(pad, pad, pad, pad)
        uiButton(button, id) {
            // The displayed session may have changed, stopped or lost access since rendering.
            val live = media()
            if (live == null || live.sessionToken != controller.sessionToken) {
                bar.visibility = View.GONE
                return@uiButton
            }
            runCatching {
                val state = live.playbackState
                if (!supports(state, action)) return@uiButton
                val controls = live.transportControls
                when (action) {
                    PlaybackState.ACTION_SKIP_TO_PREVIOUS -> controls.skipToPrevious()
                    PlaybackState.ACTION_SKIP_TO_NEXT -> controls.skipToNext()
                    else -> if (state?.state == PlaybackState.STATE_PLAYING) controls.pause() else controls.play()
                }
            }.onFailure { message("Команда плеера недоступна") }
        }
        return button
    }
    val prev = command(802, 741, "Предыдущий трек", android.R.drawable.ic_media_previous,
        PlaybackState.ACTION_SKIP_TO_PREVIOUS)
    val play = command(803, 846, "Воспроизвести", android.R.drawable.ic_media_play,
        PlaybackState.ACTION_PLAY_PAUSE)
    play.background = glass(48, 0x45ffffff, 0x3e426471, accent())
    val next = command(804, 951, "Следующий трек", android.R.drawable.ic_media_next,
        PlaybackState.ACTION_SKIP_TO_NEXT)

    fun updateState(state: PlaybackState?) {
        val playing = state?.state == PlaybackState.STATE_PLAYING
        note.alpha = if (playing) 1f else .64f
        play.setImageResource(if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
        play.contentDescription = if (playing) "Пауза" else "Воспроизвести"
        fun show(view: View, action: Long) {
            val available = supports(state, action)
            if (!available && view.hasFocus()) summary.requestFocus()
            view.visibility = if (available) View.VISIBLE else View.INVISIBLE
        }
        show(prev, PlaybackState.ACTION_SKIP_TO_PREVIOUS)
        show(play, PlaybackState.ACTION_PLAY_PAUSE)
        show(next, PlaybackState.ACTION_SKIP_TO_NEXT)
    }
    fun updateTrack(metadata: MediaMetadata?) {
        val description = metadata?.description
        val bitmap = description?.iconBitmap?.takeUnless { it.isRecycled }
        artwork.setImageBitmap(bitmap)
        artwork.visibility = if (bitmap == null) View.GONE else View.VISIBLE
        note.visibility = if (bitmap == null) View.VISIBLE else View.GONE
        title.text = description?.title?.toString()?.takeIf { it.isNotBlank() } ?: "Без названия"
        artist.text = description?.subtitle?.toString()
            ?: repo.apps().find { it.id == controller.packageName }?.label.orEmpty()
        summary.contentDescription = "Открыть музыку. ${title.text}. ${artist.text}"
    }

    // Recheck even for paused sessions that never send another callback after revocation.
    var changed = false
    val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { changed = true }
    }
    val check = object : Runnable {
        override fun run() {
            if (!bar.isAttachedToWindow) return
            if (root.windowVisibility == View.VISIBLE && root.isShown) {
                val live = media()
                if (live == null || live.sessionToken != controller.sessionToken) {
                    bar.visibility = View.GONE
                    artwork.setImageDrawable(null)
                    title.text = ""
                    artist.text = ""
                    summary.contentDescription = null
                    return
                }
                runCatching {
                    if (changed) {
                        updateTrack(live.metadata)
                        changed = false
                    }
                    updateState(live.playbackState)
                    bar.visibility = View.VISIBLE
                }.onFailure {
                    changed = true
                    bar.visibility = View.INVISIBLE
                }
            } else {
                bar.visibility = View.INVISIBLE
                changed = true
            }
            bar.postDelayed(this, 1000)
        }
    }
    // MainActivity restores D-pad focus immediately after setContentView.
    runCatching {
        updateTrack(controller.metadata)
        updateState(controller.playbackState)
    }.onFailure {
        changed = true
        bar.visibility = View.INVISIBLE
    }
    bar.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            runCatching { controller.registerCallback(callback) }
            v.post(check)
        }
        override fun onViewDetachedFromWindow(v: View) {
            v.removeCallbacks(check)
            runCatching { controller.unregisterCallback(callback) }
            changed = true
            artwork.setImageDrawable(null)
        }
    })
}
