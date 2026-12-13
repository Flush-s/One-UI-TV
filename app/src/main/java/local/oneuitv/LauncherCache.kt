package local.oneuitv

import android.app.ActivityManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache

// Keep only icons in use or recently displayed. Eviction must not recycle a
// bitmap which may still be on screen in a tile or a popup.
internal class LauncherCache(private val host: MainActivity) {
    private val size = host.px(200).coerceIn(80, 200)
    private val lowRam = host.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
    private val icons = object : LruCache<String, Bitmap>(if (lowRam) 3 shl 20 else 6 shl 20) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    val bytes get() = icons.size()
    fun clear() = icons.evictAll()
    fun remove(id: String) { icons.remove(id) }

    fun load(info: ResolveInfo): Drawable? {
        val id = info.activityInfo.packageName
        val bitmap = icons.get(id) ?: runCatching {
            val source = info.loadIcon(host.packageManager) ?: return null
            val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val w = source.intrinsicWidth.coerceAtLeast(1)
            val h = source.intrinsicHeight.coerceAtLeast(1)
            val scale = size.toFloat() / maxOf(w, h)
            val x = (size - (w * scale).toInt()) / 2
            val y = (size - (h * scale).toInt()) / 2
            val old = source.copyBounds()
            try {
                source.setBounds(x, y, size - x, size - y)
                source.draw(Canvas(output))
            } finally {
                source.bounds = old
            }
            output.also { icons.put(id, it) }
        }.getOrNull() ?: return null
        return BitmapDrawable(host.resources, bitmap)
    }
}
