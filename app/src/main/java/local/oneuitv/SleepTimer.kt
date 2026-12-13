package local.oneuitv

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import java.util.Locale

internal val timerOptions = listOf(15, 30, 45, 60, 90, 120)
private fun Context.boot() = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)

internal fun Context.sleepDeadline(): Long {
    val p = getSharedPreferences("launcher", Context.MODE_PRIVATE)
    return if (p.getInt("sleepBoot", -2) == boot()) p.getLong("sleepEnd", 0) else 0
}

internal fun Context.timerText(): String {
    val seconds = ((sleepDeadline() - SystemClock.elapsedRealtime() + 999) / 1000).coerceAtLeast(0)
    return if (seconds == 0L) "" else String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}

private fun Context.sleepIntent() = PendingIntent.getBroadcast(this, 3030, Intent(this, SleepAlarm::class.java),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

internal fun MainActivity.setSleepTimer(minutes: Int) {
    require(minutes == 0 || minutes in timerOptions)
    val end = if (minutes > 0) SystemClock.elapsedRealtime() + minutes * 60000L else 0L
    prefs.edit().putLong("sleepEnd", end).putInt("sleepBoot", boot()).apply()
    runCatching {
        val alarms = requireNotNull(getSystemService(AlarmManager::class.java))
        val operation = sleepIntent()
        alarms.cancel(operation)
        if (end > 0) alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, end, operation)
    }.onFailure { if (end > 0) message("Таймер доступен только в лаунчере") }
    syncSleepTimer()
}

// Only a controllable, playing session may be paused. Never send a play/pause toggle.
internal fun Context.expireSleepTimer() {
    val end = sleepDeadline()
    val lateness = SystemClock.elapsedRealtime() - end
    if (end == 0L || lateness < 0) return
    getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().remove("sleepEnd").apply()
    if (lateness > 300000L) return
    runCatching {
        getSystemService(MediaSessionManager::class.java)
            ?.getActiveSessions(ComponentName(this, MediaAccess::class.java))
            ?.firstOrNull {
                val state = it.playbackState
                state?.state == PlaybackState.STATE_PLAYING && state.actions and PlaybackState.ACTION_PAUSE != 0L
            }?.transportControls?.pause()
    }
}

class SleepAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.expireSleepTimer()
    }
}

internal fun MainActivity.timerScreen(): View {
    val page = uiPage("Таймер сна")
    val options = page.putUi(uiBox().apply { background = glass(54) }, 58, 173, 772, 805)
    (timerOptions + 0).forEachIndexed { index, minutes ->
        val text = if (minutes == 0) "Отменить таймер" else "$minutes мин"
        val row = uiOption(text, 16100 + index, 672) {
            setSleepTimer(minutes)
            back()
        }
        options.putUi(row, 50, 37 + 106 * index, 672, 92)
        row.isFocusedByDefault = index == 0
    }
    val card = page.putUi(uiBox().apply { background = glass(56) }, 875, 173, 985, 588)
    card.putUi(uiIcon("moon", 108, accent()), 55, 52, 108, 108)
    val time = card.putUi(uiText(timerText().ifEmpty { "Выключен" }, 70, true), 201, 49, 752, 115)
    time.repeatWhileVisible(1000) { time.text = timerText().ifEmpty { "Выключен" } }
    listOf("В лаунчере появится чёрный экран.", "Нажми любую стрелку, чтобы вернуться.",
        "Плеер с доступом к управлению встанет", "на паузу. В фоне возможна задержка.",
        "Питанием ТВ управляют настройки TCL.").forEachIndexed { i, line ->
        card.putUi(uiText(line, 36), 56, 205 + i * 63, 888, 60)
    }
    return page
}
