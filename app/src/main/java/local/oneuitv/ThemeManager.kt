package local.oneuitv

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.widget.ImageView
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.TextClock
import android.widget.TextView
import kotlin.math.min
import kotlin.math.roundToInt

fun MainActivity.px(value: Int): Int {
    val dm = resources.displayMetrics
    return (value * min(dm.widthPixels / 1920f, dm.heightPixels / 1080f)).roundToInt()
}

internal val uiAccents = intArrayOf(0xffa5f5df.toInt(), 0xffaccfff.toInt(),
    0xffceb7ff.toInt(), 0xffffb899.toInt(), 0xffd5dae4.toInt())

fun MainActivity.accent(): Int = prefs.getInt("accent", uiAccents[0]).takeIf { it in uiAccents }
    ?: uiAccents[0]

internal fun MainActivity.glass(radius: Int = 56, top: Int = 0xac43505f.toInt(),
                                bottom: Int = 0xd71a202a.toInt(), edge: Int = 0x58dde9f6) =
    GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(top, bottom)).apply {
        cornerRadius = px(radius).toFloat()
        if (edge != 0) setStroke(px(2).coerceAtLeast(1), edge)
        // Keep opaque accents, toggles, keyboard focus and icon artwork legible.
        if (Color.alpha(top) in 1..254 && top != bottom) {
            alpha = prefs.getInt("glassOpacity", 100).coerceIn(40, 100) * 255 / 100
        }
    }

internal fun MainActivity.uiBox() = FrameLayout(this).apply {
    clipChildren = false
    clipToPadding = false
}

internal fun <T : View> FrameLayout.putUi(child: T, x: Int, y: Int, w: Int, h: Int): T {
    val host = context as MainActivity
    addView(child, FrameLayout.LayoutParams(host.px(w), host.px(h), Gravity.TOP or Gravity.LEFT).apply {
        leftMargin = host.px(x)
        topMargin = host.px(y)
    })
    return child
}

internal fun MainActivity.uiText(value: String, size: Int, bold: Boolean = false,
                                 centered: Boolean = false) = TextView(this).apply {
    text = value
    setTextColor(Color.WHITE)
    setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size).toFloat())
    typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.DEFAULT
    gravity = Gravity.CENTER_VERTICAL or (if (centered) Gravity.CENTER_HORIZONTAL else Gravity.START)
    includeFontPadding = false
    isSingleLine = true
    ellipsize = TextUtils.TruncateAt.END
    setShadowLayer(3f, 0f, 1f, 0x66000000)
}

internal fun MainActivity.uiClock(size: Int, pattern: String = "HH:mm") = TextClock(this).apply {
    format12Hour = pattern
    format24Hour = pattern
    setTextColor(Color.WHITE)
    setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size).toFloat())
    typeface = Typeface.create(if (size > 90) "sans-serif-light" else "sans-serif", Typeface.NORMAL)
    includeFontPadding = false
    gravity = Gravity.CENTER_VERTICAL or Gravity.START
    setShadowLayer(4f, 0f, 1f, 0x70000000)
}

internal fun MainActivity.uiPage(title: String? = null) = uiBox().also { page ->
    page.addView(wallpaper(), -1, -1)
    if (title != null) {
        page.putUi(uiText(title, 79), 65, 41, 1260, 111)
        if (prefs.getBoolean("clock", true)) page.putUi(uiClock(62), 1663, 51, 221, 88)
    }
}

internal fun MainActivity.uiButton(view: View, key: Int, action: () -> Unit) {
    view.id = key
    view.setOnClickListener { action() }
    // Search results are horizontal app tiles. Keep the keyboard and filters independent.
    if (key in 1080..1082 && view is FrameLayout) {
        bindAppFocus(view, view.getChildAt(0), view.getChildAt(1) as TextView)
    } else focusTile(view)
}

private object AppShape : ViewOutlineProvider() {
    override fun getOutline(view: View, outline: Outline) {
        outline.setRoundRect(0, 0, view.width, view.height, min(view.width, view.height) * .25f)
    }
}

private class AppArtwork(host: MainActivity) : FrameLayout(host) {
    private var softwareMask: Path? = null

    init {
        outlineProvider = AppShape
        clipToOutline = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        softwareMask = null
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (canvas.isHardwareAccelerated) return super.dispatchDraw(canvas)
        // Software canvases don't apply the RenderNode outline.
        val mask = softwareMask ?: Path().apply {
            val r = min(width, height) * .25f
            addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, Path.Direction.CW)
            softwareMask = this
        }
        val saved = canvas.save()
        canvas.clipPath(mask)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(saved)
    }
}

// Draw only outside the logo. The four edges share one falloff and the corners
// share one radial gradient. No offscreen blur, bitmap copies or per-frame shaders.
private class GlassHalo(host: MainActivity, size: Int, pad: Int, color: Int) : View(host) {
    private val side = size + 2f * pad
    private val bevel = pad * .44f
    private val inset = pad - bevel
    private val radius = size * .25f + bevel
    private val center = inset + radius
    private val face = RectF(inset, inset, side - inset, side - inset)
    private val corner = RectF(0f, 0f, 2 * center, 2 * center)
    private val tint = color and 0xffffff
    private val glow = tint or 0x79_000000
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, 0f, inset, tint, glow, Shader.TileMode.CLAMP)
    }
    private val curve = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        // Match the straight edges: the glow starts outside the bevel only.
        val start = radius / center
        shader = RadialGradient(center, center, center, intArrayOf(tint, tint, glow, tint),
            floatArrayOf(0f, start, start, 1f), Shader.TileMode.CLAMP)
    }
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, side * .3f, side,
            intArrayOf(0xa6ffffff.toInt(), tint or 0x46_000000, 0x23ffffff, tint or 0x74_000000),
            floatArrayOf(0f, .28f, .63f, 1f), Shader.TileMode.CLAMP)
    }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = host.px(3).coerceAtLeast(1).toFloat()
        shader = LinearGradient(0f, 0f, side * .23f, side,
            intArrayOf(Color.WHITE, 0x70ffffff, 0x35ffffff, 0xbcffffff.toInt()),
            floatArrayOf(0f, .25f, .68f, 1f), Shader.TileMode.CLAMP)
    }
    private val artwork = Path().apply {
        addRoundRect(pad.toFloat(), pad.toFloat(), side - pad, side - pad,
            size * .25f, size * .25f, Path.Direction.CW)
    }

    var pressChanged: (() -> Unit)? = null
    private var held = false

    init {
        tag = "tileFocus"
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isDuplicateParentStateEnabled = true
        visibility = INVISIBLE
        alpha = 0f
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        val pressed = android.R.attr.state_pressed in drawableState
        if (held != pressed) {
            held = pressed
            pressChanged?.invoke()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val saved = canvas.save()
        canvas.clipOutPath(artwork)
        repeat(4) {
            canvas.drawRect(center, 0f, side - center, inset, edge)
            canvas.drawArc(corner, 180f, 90f, true, curve)
            canvas.rotate(90f, side / 2, side / 2)
        }
        canvas.drawRoundRect(face, radius, radius, glass)
        canvas.drawRoundRect(face, radius, radius, rim)
        canvas.restoreToCount(saved)
    }
}

internal fun MainActivity.bindAppFocus(tile: FrameLayout, icon: View, label: TextView?) {
    val bounds = icon.layoutParams as FrameLayout.LayoutParams
    val pad = min(px(22), bounds.width / 8).coerceAtLeast(2)
    val side = bounds.width + 2 * pad
    val halo = GlassHalo(this, bounds.width, pad, glowColor(icon))
    tile.addView(halo, FrameLayout.LayoutParams(side, side, Gravity.TOP or Gravity.LEFT).apply {
        leftMargin = bounds.leftMargin - pad
        topMargin = bounds.topMargin - pad
    })
    val lowCost = constrained || prefs.getBoolean("lightweight", true)
    val duration = when (prefs.getInt("motionMs", 180)) {
        0 -> 0L
        100 -> 100L
        else -> if (lowCost) 120L else 180L
    }
    val easing = DecelerateInterpolator()
    val resting = 0xc2ffffff.toInt()
    label?.setTextColor(resting)
    tile.isFocusable = true
    tile.setDefaultFocusHighlightEnabled(false)
    fun transition() {
        val active = tile.isFocused
        val pressed = active && tile.isPressed
        val scale = if (active && !pressed) 1.06f else 1f
        val opacity = when {
            !active -> 0f
            prefs.getBoolean("night", false) -> .62f
            else -> 1f
        }
        icon.animate().cancel()
        halo.animate().cancel()
        halo.translationX = 0f
        halo.translationY = 0f
        if (active) halo.visibility = View.VISIBLE
        if (duration == 0L || !tile.isLaidOut || !ValueAnimator.areAnimatorsEnabled()) {
            icon.scaleX = scale
            icon.scaleY = scale
            halo.scaleX = scale
            halo.scaleY = scale
            halo.alpha = opacity
            if (!active) halo.visibility = View.INVISIBLE
        } else {
            val ms = if (pressed) 75L else duration
            val lift = if (active && !pressed && !lowCost) -px(5).toFloat() else 0f
            icon.animate().scaleX(scale).scaleY(scale).translationY(lift).setDuration(ms).setInterpolator(easing).start()
            if (active && !pressed) moveGlass(tile, halo)
            halo.animate().scaleX(scale).scaleY(scale).alpha(opacity).setDuration(ms)
                .translationY(lift).translationX(0f)
                .setInterpolator(easing).withEndAction {
                    if (!tile.isFocused) halo.visibility = View.INVISIBLE
                }.start()
        }
    }
    halo.pressChanged = { transition() }
    tile.setOnFocusChangeListener { _, active ->
        tile.translationZ = if (active) px(6).toFloat() else 0f
        transition()
        label?.apply {
            setTextColor(if (active) Color.WHITE else resting)
            typeface = if (active) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.DEFAULT
            setShadowLayer(px(if (active) 8 else 3).toFloat(), 0f, 1f,
                if (active) 0xf0082933.toInt() else 0x66000000)
        }
    }
}

internal val focusInk = 0xff102024.toInt()
internal val focusMint = 0xffa5f5df.toInt()

internal fun MainActivity.scaleFocus(view: View, factor: Float) {
    val duration = if (prefs.getBoolean("lightweight", true)) 100L
                   else prefs.getInt("motionMs", 140).toLong()
    view.animate().cancel()
    if (duration <= 0L || !view.isLaidOut || !ValueAnimator.areAnimatorsEnabled()) {
        view.scaleX = factor
        view.scaleY = factor
    } else {
        view.animate().scaleX(factor).scaleY(factor).setDuration(duration)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    }
}

// Keep focus, physical key-down and the applied catalog filter independent of animations.
internal fun MainActivity.focusKey(view: TextView, id: Int, category: Boolean = false, action: () -> Unit) {
    val pressed = intArrayOf(android.R.attr.state_pressed)
    val focused = intArrayOf(android.R.attr.state_focused)
    val selected = intArrayOf(android.R.attr.state_selected)
    val idle = intArrayOf()
    val rest = view.background
    view.id = id
    view.isFocusable = true
    view.setDefaultFocusHighlightEnabled(false)
    view.setOnClickListener { action() }
    val radius = px(60).toFloat()
    fun fill(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radius
        setColor(color)
    }
    view.background = StateListDrawable().apply {
        addState(pressed, fill(Color.WHITE))
        addState(focused, fill(focusMint).apply { setStroke(px(3).coerceAtLeast(1), Color.WHITE) })
        if (category) addState(selected, fill(0xff304d50.toInt()).apply {
            setStroke(px(3).coerceAtLeast(1), focusMint)
        })
        addState(idle, rest ?: fill(Color.TRANSPARENT))
    }
    view.setTextColor(ColorStateList(arrayOf(pressed, focused, idle),
        intArrayOf(focusInk, focusInk, Color.WHITE)))
    view.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
    view.setOnFocusChangeListener { v, active ->
        v.translationZ = if (active) px(6).toFloat() else 0f
        scaleFocus(v, when { !active -> 1f; category -> 1.08f; else -> 1.12f })
    }
}

private class MintRing(val host: MainActivity, val radius: Int) : Drawable() {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val color = host.accent()
    private val border = host.px(4).coerceAtLeast(2).toFloat()
    private val rect = RectF()

    override fun draw(canvas: Canvas) {
        rect.set(bounds)
        rect.inset(border / 2, border / 2)
        val r = min(host.px(radius).toFloat(), min(rect.height(), rect.width()) / 2)
        pen.color = color
        for (i in 5 downTo 1) {
            pen.strokeWidth = border * (1 + 1.65f * i)
            pen.alpha = 8 + (5 - i) * 6
            canvas.drawRoundRect(rect, r, r, pen)
        }
        pen.strokeWidth = border
        pen.alpha = 255
        canvas.drawRoundRect(rect, r, r, pen)
        pen.color = Color.WHITE
        pen.alpha = 155
        pen.strokeWidth = border / 2
        canvas.drawRoundRect(rect, r, r, pen)
    }

    override fun setAlpha(alpha: Int) { pen.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { pen.colorFilter = filter }
    @Deprecated("Compatibility")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

fun MainActivity.focusTile(view: View, radius: Int = 48, scale: Float = 1.025f) {
    view.isFocusable = true
    view.setDefaultFocusHighlightEnabled(false)
    val original = view.foreground
    val ring = MintRing(this, radius)
    val activeFrame = original?.let { LayerDrawable(arrayOf(it, ring)) } ?: ring
    view.setOnFocusChangeListener { v, active ->
        v.foreground = if (active) activeFrame else original
        scaleFocus(v, if (active) scale else 1f)
    }
}

internal fun View.whenFocused(action: () -> Unit) {
    val previous = onFocusChangeListener
    setOnFocusChangeListener { v, focused ->
        previous?.onFocusChange(v, focused)
        if (focused) action()
    }
}

fun MainActivity.wallpaper(): View = RibbonView(this, wallpaperKey())
    .also { it.tag = "wallpaper"; applyWallpaperEffects(it) }

// Keep one type for theme previews, the desktop and full-screen wallpaper.
internal class RibbonView(host: MainActivity, theme: String) : ImageView(host) {
    var drift: android.animation.ValueAnimator? = null
    private var displayed: String? = null
    fun showWallpaper(theme: String) {
        if (displayed == theme) return
        displayed = theme
        setImageResource(when (theme) {
            "north" -> R.drawable.north
            "graphite" -> R.drawable.graphite
            else -> R.drawable.dusk
        })
    }

    init {
        scaleType = ScaleType.CENTER_CROP
        showWallpaper(theme)
        foreground = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x39091320, 0x00091320, 0x8c050a12.toInt()))
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) drift?.start() else drift?.cancel()
    }

    override fun onDetachedFromWindow() {
        drift?.cancel()
        super.onDetachedFromWindow()
    }
}

fun MainActivity.uiIcon(name: String, size: Int, tint: Int = Color.WHITE): View =
    object : View(this) {
        private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = tint
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 1.65f
        }
        private val path = Path()
        init {
            minimumWidth = px(size)
            minimumHeight = px(size)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        override fun onDraw(canvas: Canvas) {
            val scale = min(width, height) / 24f
            canvas.save()
            canvas.translate((width - scale * 24) / 2, (height - scale * 24) / 2)
            canvas.scale(scale, scale)
            fun line(x: Int, y: Int, u: Int, v: Int) =
                canvas.drawLine(x.toFloat(), y.toFloat(), u.toFloat(), v.toFloat(), pen)
            fun circle(x: Int, y: Int, r: Float) = canvas.drawCircle(x.toFloat(), y.toFloat(), r, pen)
            fun route(vararg points: Int) {
                path.reset()
                path.moveTo(points[0].toFloat(), points[1].toFloat())
                for (i in 2 until points.size step 2) path.lineTo(points[i].toFloat(), points[i+1].toFloat())
                canvas.drawPath(path, pen)
            }
            fun rect(x: Float, y: Float, u: Float, v: Float) = canvas.drawRoundRect(x,y,u,v,3f,3f,pen)
            when (name) {
                "search" -> { circle(10,10,7.3f); line(15,15,22,22) }
                "hdmi", "input", "inputs" -> { route(1,7,23,7,23,13,19,17,5,17,1,13,1,7); line(6,12,18,12) }
                "controls", "sliders" -> for (i in 0..2) {
                    val y = 5 + i * 7
                    val x = listOf(15,8,14)[i]
                    line(2,y,x-3,y); circle(x,y,2.4f); line(x+3,y,22,y)
                }
                "settings", "system" -> {
                    circle(12,12,3.8f)
                    for (i in 0..7) {
                        route(9,4,10,2,14,2,15,4)
                        canvas.rotate(45f,12f,12f)
                    }
                }
                "wifi" -> {
                    for (i in 0..2) {
                        val r = 5f + i * 5f
                        canvas.drawArc(12f-r,20f-r,12f+r,20f+r,226f,88f,false,pen)
                    }
                    circle(12,20,.75f)
                }
                "bluetooth" -> route(5,6,18,17,11,22,11,2,18,7,5,18)
                "home" -> route(2,10,12,2,22,10,22,21,15,21,15,15,9,15,9,21,2,21,2,10)
                "image", "gallery" -> { rect(2f,3f,22f,21f); circle(8,9,1.8f); route(3,18,9,13,12,16,16,11,21,16) }
                "sound", "volume" -> {
                    route(2,9,6,9,11,5,11,19,6,15,2,15,2,9)
                    canvas.drawArc(10f,6f,18f,18f,-55f,110f,false,pen)
                    canvas.drawArc(9f,2f,22f,22f,-55f,110f,false,pen)
                }
                "performance" -> { canvas.drawArc(2f,4f,22f,24f,154f,232f,false,pen); line(12,14,17,9); circle(12,14,1f) }
                "music" -> { route(8,18,8,5,20,2,20,15); line(8,9,20,6); circle(5,18,3f); circle(17,15,3f) }
                "moon" -> { path.reset(); path.moveTo(11f,2f); path.cubicTo(-9f,9f,9f,34f,22f,13f); path.quadTo(10f,17f,11f,2f); canvas.drawPath(path,pen) }
                "close" -> { line(5,5,19,19); line(5,19,19,5) }
                "check" -> route(3,12,9,18,21,6)
                "plus" -> { line(3,12,21,12); line(12,3,12,21) }
                "minus" -> line(3,12,21,12)
                "left", "back" -> route(15,5,8,12,15,19)
                "right" -> route(9,5,16,12,9,19)
                "more" -> for (x in 4..20 step 8) circle(x,12,1.2f)
                "folder" -> route(2,5,9,5,11,8,22,8,22,20,2,20,2,5)
                "eye", "hide" -> {
                    path.reset(); path.moveTo(2f,12f); path.quadTo(12f,-2f,22f,12f); path.quadTo(12f,26f,2f,12f)
                    canvas.drawPath(path, pen); circle(12,12,3f); line(3,21,21,3)
                }
                "info" -> { circle(12,12,10f); line(12,11,12,17); circle(12,7,.55f) }
                "move" -> repeat(4) { route(9,5,12,2,15,5); line(12,2,12,12); canvas.rotate(90f,12f,12f) }
                "edit" -> { route(3,21,5,15,18,2,22,6,9,19,3,21); line(15,5,19,9) }
                "mic" -> { rect(9f,2f,15f,14f); canvas.drawArc(5f,4f,19f,18f,0f,180f,false,pen); line(12,18,12,22) }
                "apps" -> for (x in 5..19 step 7) for (y in 5..19 step 7) circle(x,y,1.1f)
                "play" -> route(6,3,20,12,6,21,6,3)
                "pause" -> { line(8,5,8,19); line(16,5,16,19) }
                "next" -> { route(5,5,16,12,5,19,5,5); line(19,5,19,19) }
                "prev" -> { route(19,5,8,12,19,19,19,5); line(5,5,5,19) }
                "heart" -> {
                    path.reset(); path.moveTo(12f,21f); path.cubicTo(-9f,8f,7f,-3f,12f,7f)
                    path.cubicTo(17f,-3f,33f,8f,12f,21f); canvas.drawPath(path,pen)
                }
                "queue" -> for (y in 5..19 step 7) { circle(3,y,.6f); line(8,y,21,y) }
                "sun" -> {
                    circle(12,12,5f)
                    repeat(8) { line(12,2,12,4); canvas.rotate(45f,12f,12f) }
                }
                "blur" -> for (x in 4..20 step 4) for (y in 4..20 step 4) {
                    if ((x-12)*(x-12)+(y-12)*(y-12) < 110) circle(x,y,if (x > 12) .15f else .7f)
                }
                "animations" -> { rect(2f,9f,15f,22f); route(7,8,7,5,19,5,19,17,16,17); route(11,2,22,2,22,13) }
                "shuffle" -> { route(2,6,6,6,17,18,22,18); route(2,18,6,18,17,6,22,6); route(19,3,22,6,19,9); route(19,15,22,18,19,21) }
                "repeat" -> repeat(2) { route(3,12,3,7,19,7); route(16,3,20,7,16,11); canvas.rotate(180f,12f,12f) }
                "storage" -> { route(2,15,6,5,18,5,22,15); rect(2f,13f,22f,20f); circle(18,16,.6f) }
                "maximize" -> rect(4f,4f,20f,20f)
                else -> circle(12,12,8f)
            }
            canvas.restore()
        }
    }

fun MainActivity.uiIconButton(name: String, id: Int, action: () -> Unit): FrameLayout {
    val box = uiBox()
    box.background = glass(52)
    box.putUi(uiIcon(name, 49), 24, 24, 49, 49)
    box.contentDescription = when (name) {
        "search" -> "Поиск"
        "settings" -> "Настройки"
        "hdmi" -> "Источники"
        "controls" -> "Быстрые настройки"
        "more" -> "Ещё"
        "close" -> "Закрыть"
        "mic" -> "Голосовой поиск"
        else -> name
    }
    uiButton(box, id, action)
    return box
}

fun MainActivity.appIcon(app: TvApp, size: Int): FrameLayout {
    val icon = AppArtwork(this)
    val artwork = app.icon
    if (artwork == null) icon.background = glass(size / 4, 0xff3a4655.toInt(), 0xff171c24.toInt(), 0x38ffffff)
    if (artwork != null) {
        icon.putUi(ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageDrawable(artwork.constantState?.newDrawable(resources) ?: artwork)
        }, 0, 0, size, size)
    } else if (app.id.startsWith("@folder")) {
        icon.putUi(uiIcon("folder", size / 2), size / 4, size / 4, size / 2, size / 2)
    } else {
        icon.putUi(uiText(app.label.take(1), size / 2, true, true), 0, 0, size, size)
    }
    return icon
}
