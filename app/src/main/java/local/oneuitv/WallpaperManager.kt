package local.oneuitv

import android.view.View
import java.util.WeakHashMap

internal val wallpaperKeys = listOf("dusk", "north", "graphite")
private val started = WeakHashMap<MainActivity, Boolean>()

private fun MainActivity.rotateWallpaper(steps: Long, at: Long) {
    val index = wallpaperKeys.indexOf(prefs.getString("theme", "dusk")).coerceAtLeast(0)
    val next = wallpaperKeys[(index + (steps % wallpaperKeys.size).toInt()) % wallpaperKeys.size]
    prefs.edit().putString("theme", next).putLong("wallpaperAt", at).apply()
}

internal fun MainActivity.nextWallpaper() {
    val night = prefs.getBoolean("night", false) && prefs.contains("nightTheme")
    if (night) {
        val i = wallpaperKeys.indexOf(prefs.getString("nightTheme", "graphite"))
        prefs.edit().putString("nightTheme", wallpaperKeys[(i + 1) % wallpaperKeys.size]).apply()
    } else rotateWallpaper(1, System.currentTimeMillis())
    refresh()
}

private fun MainActivity.checkWallpaper() {
    val minutes = prefs.getInt("wallpaperMinutes", 0)
    val now = System.currentTimeMillis()
    if (started.put(this, true) == null && minutes == -1) rotateWallpaper(1, now)
    if (minutes <= 0) return
    val previous = prefs.getLong("wallpaperAt", 0)
    val interval = minutes * 60_000L
    if (previous <= 0L || now < previous) prefs.edit().putLong("wallpaperAt", now).apply()
    else if (now - previous >= interval) {
        val count = (now - previous) / interval
        rotateWallpaper(count, previous + count * interval)
    }
}

internal fun MainActivity.wallpaperKey(): String {
    checkWallpaper()
    val key = if (prefs.getBoolean("night", false) && prefs.contains("nightTheme")) "nightTheme" else "theme"
    return prefs.getString(key, "dusk") ?: "dusk"
}

internal fun MainActivity.tickWallpaper() {
    val current = wallpaperKey()
    val image = window.decorView.findViewWithTag<View>("wallpaper") as? RibbonView ?: return
    image.showWallpaper(current)
}
