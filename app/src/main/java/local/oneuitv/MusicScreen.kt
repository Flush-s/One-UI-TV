package local.oneuitv

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.app.AlertDialog
import android.graphics.RenderEffect
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.Rating
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.View
import android.widget.ImageView
import java.util.Locale

// The component only establishes eligibility for MediaSessionManager.
// No notification callbacks, queries, storage or forwarding.
class MediaAccess : NotificationListenerService()

private fun MainActivity.hasMediaAccess(): Boolean = runCatching {
    getSystemService(NotificationManager::class.java)
        ?.isNotificationListenerAccessGranted(ComponentName(this, MediaAccess::class.java)) == true
}.getOrDefault(false)

fun MainActivity.media(): MediaController? {
    if (!hasMediaAccess()) return null
    return runCatching {
        val sessions = getSystemService(MediaSessionManager::class.java)
            ?.getActiveSessions(ComponentName(this, MediaAccess::class.java)).orEmpty()
        sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sessions.firstOrNull()
    }.getOrNull()
}

private fun MainActivity.accessSettings() {
    val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
            ComponentName(this, MediaAccess::class.java).flattenToString())
    for (intent in listOf(detail, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) {
        if (runCatching { startActivity(intent) }.isSuccess) return
    }
    message("На этом ТВ настройки доступа к уведомлениям недоступны")
}

private fun MainActivity.openPlayer() {
    val current = media()?.packageName
    val apps = repo.apps()
    val player = apps.find { it.id == current }
        ?: apps.find { it.id in setOf("com.google.android.apps.youtube.music", "com.spotify.tv.android",
            "ru.yandex.music", "com.google.android.youtube.tvmusic") }
        ?: apps.find { it.label.contains("музык", true) || it.label.contains("music", true) }
        ?: apps.find { it.id == "com.google.android.youtube.tv" }
    if (player != null) launch(player) else go("apps")
}

private fun elapsed(ms: Long): String {
    if (ms < 0) return "–:––"
    val s = ms / 1000
    return if (s >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
    else String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
}

private class HeartIcon : Drawable() {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 6f
    }
    private val outline = Path().apply {
        moveTo(50f, 85f)
        cubicTo(36f, 73f, 11f, 53f, 11f, 34f)
        cubicTo(11f, 12f, 37f, 7f, 50f, 25f)
        cubicTo(63f, 7f, 89f, 12f, 89f, 34f)
        cubicTo(89f, 53f, 64f, 73f, 50f, 85f)
        close()
    }
    var liked = false
        set(value) {
            if (value != field) {
                field = value
                invalidateSelf()
            }
        }

    override fun draw(canvas: Canvas) {
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 100f, bounds.height() / 100f)
        pen.style = if (liked) Paint.Style.FILL else Paint.Style.STROKE
        canvas.drawPath(outline, pen)
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) { pen.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { pen.colorFilter = filter }
    @Deprecated("Deprecated in Android")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

internal class TrackLine(host: MainActivity) : View(host) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tint = host.accent()
    var progress = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }
    override fun onDraw(canvas: Canvas) {
        val r = height / 2f
        pen.strokeCap = Paint.Cap.ROUND
        pen.strokeWidth = r * .67f
        pen.color = 0x66ffffff
        canvas.drawLine(r, r, width - r, r, pen)
        val x = r + progress * (width - 2 * r)
        pen.color = tint
        canvas.drawLine(r, r, x, r, pen)
        pen.color = Color.WHITE
        canvas.drawCircle(x, r, r, pen)
    }
}

fun MainActivity.musicScreen(): View {
    val host = this
    val root = uiPage()
    if (!prefs.getBoolean("lightweight", true) && prefs.getBoolean("soften", false)) {
        val radius = px(21).coerceAtLeast(1).toFloat()
        root.getChildAt(0).setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
    }
    root.putUi(View(this).apply { setBackgroundColor(0x5321324a) }, 0, 0, 1920, 1080)
    root.putUi(uiIcon("music", 68), 76, 56, 68, 68)
    root.putUi(uiText("Музыка", 51), 185, 49, 1000, 80)
    if (prefs.getBoolean("clock", true)) root.putUi(uiClock(76), 1639, 36, 272, 98)
    val cover = root.putUi(ImageView(this), 92, 212, 712, 724).apply {
        background = glass(102)
        clipToOutline = true
        scaleType = ImageView.ScaleType.CENTER_CROP
        contentDescription = "Открыть проигрыватель"
        id = 410
        setOnClickListener { openPlayer() }
        focusTile(this, 102)
    }
    val title = root.putUi(uiText("", 83), 880, 272, 813, 116)
    val artist = root.putUi(uiText("", 46), 883, 383, 813, 74).apply { alpha = .84f }
    val hint = root.putUi(uiText("", 34), 883, 463, 925, 160).apply {
        isSingleLine = false
        maxLines = 3
    }
    val track = root.putUi(TrackLine(this), 869, 491, 976, 30)
    val position = root.putUi(uiText("", 34), 882, 525, 390, 48)
    val duration = root.putUi(uiText("", 34), 1422, 525, 408, 48).apply {
        gravity = android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL
    }
    fun option(id: Int, label: String, x: Int, w: Int, click: () -> Unit) =
        root.putUi(uiText(label, 36, centered = true), x, 648, w, 114).apply {
            background = glass(57)
            uiButton(this, id, click)
        }
    val access = option(411, "Настройки доступа", 882, 463) { accessSettings() }
    val open = option(412, "Открыть плеер", 1380, 447) { openPlayer() }

    var selected: MediaController? = null
    fun withCurrent(action: (MediaController) -> Unit) {
        val live = media()
        if (live == null || live.sessionToken != selected?.sessionToken) message("Медиасессия изменилась")
        else runCatching { action(live) }.onFailure { message("Команда недоступна") }
    }
    fun control(id: Int, label: String, icon: String, center: Int, action: (MediaController) -> Unit): android.widget.FrameLayout {
        val d = if (id == 415) 170 else 124
        val size = if (id == 415) 76 else 59
        val item = root.putUi(uiBox().apply { background = glass(d / 2) }, center - d / 2, 709 - d / 2, d, d)
        item.putUi(uiIcon(icon, size), (d - size) / 2, (d - size) / 2, size, size)
        item.contentDescription = label
        uiButton(item, id) { withCurrent(action) }
        focusTile(item, d / 2)
        return item
    }
    fun custom(controller: MediaController, key: String) {
        val action = controller.playbackState?.customActions?.find { it.action.contains(key, true) }
        if (action != null) controller.transportControls.sendCustomAction(action, null)
        else message("Плеер не поддерживает эту команду")
    }
    val shuffle = control(413, "Перемешать", "shuffle", 956) { custom(it, "shuffle") }
    val prev = control(414, "Предыдущий трек", "prev", 1148) { it.transportControls.skipToPrevious() }
    val play = control(415, "Воспроизвести", "play", 1353) {
        if (it.playbackState?.state == PlaybackState.STATE_PLAYING) it.transportControls.pause()
        else it.transportControls.play()
    }
    val pauseIcon = play.putUi(uiIcon("pause", 76), 47, 47, 76, 76)
    val next = control(416, "Следующий трек", "next", 1559) { it.transportControls.skipToNext() }
    val repeatMode = control(417, "Повтор", "repeat", 1754) { custom(it, "repeat") }
    val heart = HeartIcon()
    val like = root.putUi(ImageView(this).apply { setImageDrawable(heart) }, 1731, 332, 82, 82)
    uiButton(like, 418) {
        withCurrent {
            val liked = it.metadata?.getRating(MediaMetadata.METADATA_KEY_USER_RATING)?.hasHeart() == true
            it.transportControls.setRating(Rating.newHeartRating(!liked))
        }
    }
    var queueDialog: AlertDialog? = null
    val queue = root.putUi(uiBox().apply { background = glass(48) }, 1185, 870, 337, 93)
    queue.putUi(uiIcon("queue", 44), 53, 24, 44, 44)
    queue.putUi(uiText("Очередь", 36), 127, 0, 201, 93)
    uiButton(queue, 419) {
        withCurrent { current ->
            val items = current.queue.orEmpty()
            if (items.isEmpty()) message("Плеер не предоставил очередь") else {
                val titles = items.map { it.description.title ?: "Без названия" }.toTypedArray()
                queueDialog = AlertDialog.Builder(host).setTitle("Очередь").setItems(titles) { _, i ->
                    withCurrent { live ->
                        val allowed = (live.playbackState?.actions ?: 0L) and PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM != 0L
                        if (allowed && live.sessionToken == current.sessionToken) live.transportControls.skipToQueueItem(items[i].queueId)
                        else message("Плеер не поддерживает выбор трека")
                    }
                }.show()
            }
        }
    }
    val controls = listOf(track, position, duration, prev, play, next, like, shuffle, repeatMode, queue)
    val links = listOf("home" to "Главная", "apps" to "Приложения", "brief" to "Сводка",
        "music" to "Музыка", "desktop" to "Рабочий стол", "settings" to "Настройки")
    val symbols = listOf("home", "apps", "info", "music", "image", "settings")
    val shortcuts = links.mapIndexed { index, (page, name) ->
        root.putUi(uiIconButton(symbols[index], 430 + index) {
            if (page == "music") openPlayer() else go(page)
        }, 897 + index * 159, 855, 96, 96).apply { contentDescription = name }
    }
    val empty = listOf(hint, access, open) + shortcuts

    fun render(controller: MediaController?, metadata: MediaMetadata?, state: PlaybackState?) {
        val active = controller != null
        controls.forEach { it.visibility = if (active) View.VISIBLE else View.GONE }
        empty.forEach { it.visibility = if (active) View.GONE else View.VISIBLE }
        val artwork = metadata?.description?.iconBitmap?.takeUnless { it.isRecycled }
        if (artwork == null) cover.setImageResource(R.drawable.moon) else cover.setImageBitmap(artwork)
        if (controller == null) {
            val allowed = hasMediaAccess()
            title.text = "Нет музыки"
            artist.text = if (allowed) "Нет активного плеера" else "Управление отключено"
            hint.text = if (allowed) "Включите музыку в приложении и вернитесь сюда."
                else "Для управления плеером Android требует доступ к уведомлениям. Лаунчер не читает их содержимое."
            return
        }
        title.text = metadata?.description?.title?.toString()?.takeIf { it.isNotBlank() } ?: "Без названия"
        artist.text = metadata?.description?.subtitle?.toString()
            ?: repo.apps().find { it.id == controller.packageName }?.label.orEmpty()
        val playing = state?.state == PlaybackState.STATE_PLAYING
        play.getChildAt(0).visibility = if (playing) View.GONE else View.VISIBLE
        pauseIcon.visibility = if (playing) View.VISIBLE else View.GONE
        play.contentDescription = if (playing) "Пауза" else "Воспроизвести"
        val actions = state?.actions ?: 0L
        fun enable(v: View, allowed: Boolean) {
            v.isEnabled = allowed
            v.alpha = if (allowed) 1f else .38f
        }
        enable(shuffle, state?.customActions?.any { it.action.contains("shuffle", true) } == true)
        enable(repeatMode, state?.customActions?.any { it.action.contains("repeat", true) } == true)
        enable(prev, actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L)
        enable(next, actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L)
        val toggle = if (playing) PlaybackState.ACTION_PAUSE else PlaybackState.ACTION_PLAY
        enable(play, actions and (toggle or PlaybackState.ACTION_PLAY_PAUSE) != 0L)
        enable(like, controller.ratingType == Rating.RATING_HEART && actions and PlaybackState.ACTION_SET_RATING != 0L)
        val liked = metadata?.getRating(MediaMetadata.METADATA_KEY_USER_RATING)?.hasHeart() == true
        heart.liked = liked
        like.contentDescription = if (liked) "Убрать отметку «Нравится»" else "Нравится"
        val length = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.takeIf { it > 0 } ?: -1L
        var pos = state?.position ?: -1L
        if (playing && pos >= 0 && state.lastPositionUpdateTime > 0) {
            pos += ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong()
        }
        if (length > 0) pos = pos.coerceAtMost(length)
        position.text = elapsed(pos)
        duration.text = elapsed(length)
        track.progress = if (length > 0) pos / length.toFloat() else 0f
    }

    // Keep album art in memory only for this visible controller. Repeated metadata
    // requests would otherwise copy large bitmaps over Binder on every tick.
    var metadata: MediaMetadata? = null
    var observer: MediaController.Callback? = null
    fun disconnect() {
        queueDialog?.dismiss()
        queueDialog = null
        val old = selected
        selected = null
        observer?.let { runCatching { old?.unregisterCallback(it) } }
        observer = null
        metadata = null
        cover.setImageDrawable(null)
    }
    fun connect(live: MediaController?) {
        if (selected?.sessionToken == live?.sessionToken) return
        disconnect()
        if (live == null) return
        selected = live
        val listener = object : MediaController.Callback() {
            override fun onMetadataChanged(value: MediaMetadata?) {
                if (selected === live && hasMediaAccess()) metadata = value
            }
        }
        observer = listener
        live.registerCallback(listener)
        metadata = live.metadata
    }
    var firstDisplay = true
    controls.forEach { it.visibility = View.GONE }
    // Keep the empty-state shortcuts focusable while navigation restores the previous ID.
    val update = object : Runnable {
        override fun run() {
            if (!root.isAttachedToWindow) return
            if (root.isShown && root.windowVisibility == View.VISIBLE) {
                val initial = selected
                runCatching {
                    connect(media())
                    render(selected, metadata, selected?.playbackState)
                }.onFailure {
                    disconnect()
                    render(null, null, null)
                }
                if (firstDisplay || initial?.sessionToken != selected?.sessionToken) {
                    firstDisplay = false
                    if ((root.findFocus()?.id ?: -1) !in 430..435) when {
                        selected == null -> if (hasMediaAccess()) open.requestFocus() else access.requestFocus()
                        play.isEnabled -> play.requestFocus()
                        else -> cover.requestFocus()
                    }
                }
            } else if (selected != null) {
                disconnect()
                render(null, null, null)
            }
            root.postDelayed(this, 1000)
        }
    }
    root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) { v.post(update) }
        override fun onViewDetachedFromWindow(v: View) {
            v.removeCallbacks(update)
            disconnect()
        }
    })
    return root
}


/** A small player follows the current session only while its card is visible. */
internal fun MainActivity.bindMiniPlayer(panel: android.widget.FrameLayout, desktop: Boolean) {
    val size = if (desktop) 316 else 188
    val summary = if (desktop) panel.putUi(uiBox(), 40, 119, 596, 430)
        else panel.putUi(uiBox(), 22, 16, 641, 219)
    val cover = summary.putUi(ImageView(this).apply {
        background = glass(if (desktop) 55 else 34)
        clipToOutline = true
        scaleType = ImageView.ScaleType.CENTER_CROP
    }, if (desktop) 140 else 19, if (desktop) 5 else 15, size, size)
    val title = summary.putUi(uiText("", 41, centered = desktop),
        if (desktop) 8 else 292, if (desktop) 326 else 39, if (desktop) 580 else 340, 62)
    val artist = summary.putUi(uiText("", 33, centered = desktop),
        if (desktop) 8 else 292, if (desktop) 382 else 102, if (desktop) 580 else 340, 49)
    if (!desktop) summary.putUi(View(this).apply { setBackgroundColor(0x55ffffff) }, 251, 51, 2, 114)
    uiButton(summary, if (desktop) 1202 else 903) { go("music") }
    val track = if (desktop) panel.putUi(TrackLine(this), 68, 569, 540, 22) else null
    var selected: MediaController? = null
    val controls = mutableListOf<View>()
    fun command(name: String, label: String, id: Int, x: Int, action: Long): android.widget.FrameLayout {
        val button = panel.putUi(uiBox().apply { background = glass(51) }, x, if (desktop) 623 else 75, 100, 100)
        button.contentDescription = label
        button.putUi(uiIcon(name, 49), 25, 25, 49, 49)
        uiButton(button, id) {
            val current = media()
            if (current == null || current.sessionToken != selected?.sessionToken) return@uiButton
            runCatching {
                val state = current.playbackState
                val playing = state?.state == PlaybackState.STATE_PLAYING
                val mask = if (action == PlaybackState.ACTION_PLAY_PAUSE) action or
                    (if (playing) PlaybackState.ACTION_PAUSE else PlaybackState.ACTION_PLAY) else action
                if ((state?.actions ?: 0L) and mask == 0L) return@uiButton
                when (action) {
                    PlaybackState.ACTION_SKIP_TO_PREVIOUS -> current.transportControls.skipToPrevious()
                    PlaybackState.ACTION_SKIP_TO_NEXT -> current.transportControls.skipToNext()
                    else -> if (playing) current.transportControls.pause() else current.transportControls.play()
                }
            }.onFailure { message("Команда недоступна") }
        }
        controls.add(button)
        return button
    }
    val play = command("play", "Воспроизвести", if (desktop) 1221 else 904,
        if (desktop) 288 else 694, PlaybackState.ACTION_PLAY_PAUSE)
    val pause = play.putUi(uiIcon("pause", 49), 25, 25, 49, 49)
    val prev = if (desktop) command("prev", "Предыдущий трек", 1220, 139, PlaybackState.ACTION_SKIP_TO_PREVIOUS) else null
    val next = if (desktop) command("next", "Следующий трек", 1222, 438, PlaybackState.ACTION_SKIP_TO_NEXT) else null
    var changed = true
    var length = 0L
    val listener = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { changed = true }
    }
    fun clear() {
        runCatching { selected?.unregisterCallback(listener) }
        selected = null
        length = 0
        changed = true
        cover.setImageResource(R.drawable.moon)
        title.text = "Открыть плеер"
        artist.text = "Нет активного плеера"
        for (v in controls) {
            if (v.hasFocus()) summary.requestFocus()
            v.visibility = View.GONE
        }
        track?.visibility = View.GONE
    }
    clear()
    fun update(live: MediaController) {
        if (selected?.sessionToken != live.sessionToken) {
            clear()
            selected = live
            live.registerCallback(listener)
        }
        if (changed) {
            val meta = live.metadata
            val art = meta?.description?.iconBitmap?.takeUnless { it.isRecycled }
            if (art == null) cover.setImageResource(R.drawable.moon) else cover.setImageBitmap(art)
            title.text = meta?.description?.title ?: "Без названия"
            artist.text = meta?.description?.subtitle ?: repo.apps().find { it.id == live.packageName }?.label.orEmpty()
            length = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            changed = false
        }
        val state = live.playbackState
        val playing = state?.state == PlaybackState.STATE_PLAYING
        val actions = state?.actions ?: 0L
        fun show(view: View?, mask: Long) {
            if (view == null) return
            val allowed = actions and mask != 0L
            if (!allowed && view.hasFocus()) summary.requestFocus()
            view.visibility = if (allowed) View.VISIBLE else View.GONE
        }
        show(prev, PlaybackState.ACTION_SKIP_TO_PREVIOUS)
        show(next, PlaybackState.ACTION_SKIP_TO_NEXT)
        show(play, PlaybackState.ACTION_PLAY_PAUSE or (if (playing) PlaybackState.ACTION_PAUSE else PlaybackState.ACTION_PLAY))
        play.contentDescription = if (playing) "Пауза" else "Воспроизвести"
        play.getChildAt(0).visibility = if (playing) View.GONE else View.VISIBLE
        pause.visibility = if (playing) View.VISIBLE else View.GONE
        if (track != null) {
            var position = state?.position ?: -1L
            if (playing && state != null && position >= 0 && state.lastPositionUpdateTime > 0) {
                position += ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong()
            }
            track.visibility = if (length > 0 && position >= 0) View.VISIBLE else View.GONE
            track.progress = if (length > 0) position / length.toFloat() else 0f
        }
    }
    val poll = object : Runnable {
        override fun run() {
            if (!panel.isAttachedToWindow) return
            val live = if (panel.isShown && panel.windowVisibility == View.VISIBLE) media() else null
            if (live != null) runCatching { update(live) }.onFailure { clear() }
            else if (selected != null) clear()
            panel.postDelayed(this, 1000)
        }
    }
    panel.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) { v.post(poll) }
        override fun onViewDetachedFromWindow(v: View) {
            v.removeCallbacks(poll)
            clear()
        }
    })
}
