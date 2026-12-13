package local.oneuitv

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import java.lang.ref.WeakReference
import java.util.WeakHashMap

// Sample only the small in-memory icon. Never read a hardware bitmap back from the GPU.
internal fun MainActivity.glowColor(icon: View): Int {
    val image = (icon as? FrameLayout)?.getChildAt(0) as? ImageView
    val pixels = (image?.drawable as? BitmapDrawable)?.bitmap ?: return accent()
    if (pixels.config == Bitmap.Config.HARDWARE || pixels.isRecycled) return accent()
    var weight = 0
    var red = 0
    var green = 0
    var blue = 0
    for (x in 1..7) for (y in 1..7) {
        val c = pixels.getPixel(x * pixels.width / 8, y * pixels.height / 8)
        if (Color.alpha(c) < 160) continue
        val r = Color.red(c)
        val g = Color.green(c)
        val b = Color.blue(c)
        val saturation = maxOf(r, g, b) - minOf(r, g, b)
        if (saturation < 36) continue
        weight += saturation
        red += r * saturation
        green += g * saturation
        blue += b * saturation
    }
    if (weight == 0) return accent()
    fun pastel(channel: Int) = 78 + (channel / weight * 177 / 255)
    return Color.rgb(pastel(red), pastel(green), pastel(blue))
}

// A weak link keeps an old home or search hierarchy out of the animation cache.
private val glassTarget = WeakHashMap<MainActivity, WeakReference<View>>()

internal fun MainActivity.moveGlass(tile: View, halo: View) {
    val old = glassTarget.put(this, WeakReference(tile))?.get() ?: return
    if (old === tile || !old.isAttachedToWindow || old.parent !== tile.parent) return
    val dx = (old.left - tile.left).toFloat()
    val dy = (old.top - tile.top).toFloat()
    val limit = halo.width * .22f
    halo.translationX = dx.coerceIn(-limit, limit)
    halo.translationY = dy.coerceIn(-limit, limit)
}

internal fun MainActivity.animatePageIn(page: View) {
    if (!ValueAnimator.areAnimatorsEnabled() || prefs.getInt("motionMs", 150) == 0) return
    val light = constrained || prefs.getBoolean("lightweight", true)
    page.translationY = px(if (light) 8 else 22).toFloat()
    if (!light) page.alpha = .84f
    page.animate().translationY(0f).alpha(1f)
        .setDuration(if (light) 100 else 175).setInterpolator(DecelerateInterpolator()).start()
}
