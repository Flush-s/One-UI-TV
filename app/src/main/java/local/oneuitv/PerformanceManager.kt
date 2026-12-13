package local.oneuitv

import android.animation.ValueAnimator
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.StatFs
import android.view.View
import android.widget.ImageView
import java.util.Locale
import kotlin.math.roundToInt
import android.view.animation.AccelerateDecelerateInterpolator

internal fun MainActivity.applyWallpaperEffects(background: RibbonView) {
    if (constrained || prefs.getBoolean("lightweight", true)) return
    if (prefs.getBoolean("soften", false)) {
        val radius = px(15).coerceAtLeast(1).toFloat()
        background.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
    }
    if (!prefs.getBoolean("live", false)) return
    // Animate the existing display list. Stop completely when the launcher is hidden.
    background.drift = ValueAnimator.ofFloat(1f, 1.075f).apply {
        duration = 18000L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener {
            background.scaleX = it.animatedValue as Float
            background.scaleY = background.scaleX
        }
    }
}

internal class TvStorage(host: MainActivity) {
    private val disk = StatFs(host.filesDir.path)
    val freeRatio = (disk.availableBytes.toFloat() / disk.totalBytes.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val lowSpace = freeRatio < .10f || disk.availableBytes < 512L * 1024 * 1024
    val free = format(disk.availableBytes)
    val total = format(disk.totalBytes)
    private fun format(bytes: Long) = String.format(Locale.forLanguageTag("ru"), "%.2f ГиБ", bytes / 1073741824.0)
}

fun MainActivity.performanceScreen(): View {
    val page = uiPage("Быстродействие")
    val light = prefs.getBoolean("lightweight", true)
    val left = page.putUi(uiBox().apply {
        background = glass(65)
        clipToOutline = true
    }, 66, 266, 810, 727)
    left.putUi(ImageView(this).apply {
        setImageResource(R.drawable.leaf)
        scaleType = ImageView.ScaleType.CENTER_CROP
    }, 0, 0, 810, 572)
    left.putUi(View(this).apply { background = glass(0, 0x0012222d, 0xff172732.toInt(), 0) }, 0, 495, 810, 180)
    left.putUi(uiText("Лёгкий режим", 53), 71, 565, 535, 117)
    left.putUi(switchView(light, 134, 70), 617, 590, 134, 70)
    left.stateDescription = if (light) "Включён" else "Выключен"
    uiButton(left, 620) {
        prefs.edit().putBoolean("lightweight", !light).apply()
        refresh()
    }
    left.isFocusedByDefault = true
    val panel = page.putUi(uiBox().apply { background = glass(65) }, 910, 266, 947, 727)
    val motion = if (light) 100 else prefs.getInt("motionMs", 150)
    val duration = when (motion) { 0 -> "Выкл."; 100 -> "Короткие"; else -> "Обычные" }
    panel.putUi(uiOption("Анимации", 621, 874, value = duration, icon = "animations") {
        val next = when (motion) { 100 -> 150; 150 -> 0; else -> 100 }
        prefs.edit().putBoolean("lightweight", false).putInt("motionMs", next).apply()
        refresh()
    }, 36, 27, 874, 114)
    listOf("Размытие фона" to "soften", "Живые обои" to "live").forEachIndexed { i, (name, key) ->
        val enabled = !light && prefs.getBoolean(key, false)
        val option = uiOption(name, 622 + i, 874, checked = enabled, icon = if (i == 0) "blur" else "image") {
            prefs.edit().putBoolean("lightweight", false).putBoolean(key, !enabled).apply()
            refresh()
        }
        panel.putUi(option, 36, 143 + 116 * i, 874, 114)
    }
    panel.putUi(uiOption("Обслуживание ТВ", 624, 874, icon = "storage") {
        go("care")
    }, 36, 375, 874, 114)
    repeat(4) { separator(panel, 37, 143 + 116 * it, 873) }
    val storage = TvStorage(this)
    val occupied = 1f - storage.freeRatio
    val meter = panel.putUi(uiBox().apply { background = glass(28) }, 48, 554, 857, 54)
    meter.putUi(View(this).apply { background = glass(28, accent(), 0xff57aa94.toInt(), 0) },
        0, 0, (857 * occupied).roundToInt(), 54)
    val percent = (occupied * 100).roundToInt()
    meter.putUi(uiText("$percent%", 34, centered = true), ((857 * occupied).roundToInt() - 115).coerceAtLeast(0), 0, 106, 54)
    meter.contentDescription = "Занято $percent%"
    panel.putUi(uiText("Свободно ${storage.free} из ${storage.total}", 36), 49, 609, 859, 72)
    return page
}
