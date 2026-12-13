package local.oneuitv

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

internal val ambientModes = listOf("Часы", "Природа", "Галерея", "Мои фото")

@Suppress("DEPRECATION")
internal fun MainActivity.pickAmbientPhotos() {
    val request = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        type = "image/*"
        addCategory(Intent.CATEGORY_OPENABLE)
        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
    }
    runCatching { startActivityForResult(request, 19100) }
        .onFailure { message("Для выбора фото нужен системный файловый менеджер") }
}

private const val READ = Intent.FLAG_GRANT_READ_URI_PERMISSION
private val imageReader by lazy { Executors.newSingleThreadExecutor() }

internal fun MainActivity.acceptAmbientPhotos(data: Intent?) {
    if (data == null) return
    val candidates = buildSet {
        data.data?.let(::add)
        data.clipData?.let { clip ->
            repeat(clip.itemCount.coerceAtMost(24)) { clip.getItemAt(it).uri?.let(::add) }
        }
    }
    val pictures = candidates.filter { it.scheme == "content" }.take(24).mapNotNull { uri ->
        runCatching {
            contentResolver.takePersistableUriPermission(uri, READ)
            uri.toString()
        }.getOrNull()
    }.toSet()
    if (pictures.isEmpty()) return message("Нет постоянного доступа к выбранным фото")
    saveAlbum(pictures)
}

internal fun MainActivity.saveAlbum(pictures: Set<String>) {
    val old = prefs.getStringSet("ambientPhotos", emptySet()).orEmpty()
    prefs.edit().putStringSet("ambientPhotos", pictures)
        .putInt("ambientMode", if (pictures.isEmpty()) 1 else 3).apply()
    for (removed in old - pictures) runCatching {
        contentResolver.releasePersistableUriPermission(Uri.parse(removed), READ)
    }
    refresh()
}

private class Slide(private val host: MainActivity, private val mode: Int,
                    private val caption: android.widget.TextView? = null) : ImageView(host), Runnable {
    private val photos = intArrayOf(R.drawable.photo1, R.drawable.photo2, R.drawable.photo3,
        R.drawable.photo4, R.drawable.photo5, R.drawable.photo6)
    private val collection = intArrayOf(R.drawable.art_436535, R.drawable.art_45434,
        R.drawable.art_437853, R.drawable.art_436121)
    private val credits = listOf("Винсент ван Гог    ·    Пшеничное поле с кипарисами",
        "Кацусика Хокусай    ·    Большая волна в Канагаве",
        "Уильям Тёрнер    ·    Венеция, вид от церкви Санта-Мария-делла-Салюте",
        "Эдгар Дега    ·    Женщина у вазы с цветами")
    private val album = host.prefs.getStringSet("ambientPhotos", emptySet()).orEmpty().sorted()
    private var position = 0
    private var generation = 0
    private var moving = false

    init {
        scaleType = if (mode >= 2) ScaleType.FIT_CENTER else ScaleType.CENTER_CROP
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onVisibilityAggregated(visible: Boolean) {
        super.onVisibilityAggregated(visible)
        if (visible && !moving) {
            moving = true
            run()
        } else if (!visible) stop()
    }

    private fun stop() {
        moving = false
        generation++
        removeCallbacks(this)
        animate().cancel()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    override fun run() {
        if (!moving) return
        val index = position++
        val token = ++generation
        if (mode == 3 && album.isNotEmpty()) {
            val uri = Uri.parse(album[index % album.size])
            val resolver = host.contentResolver
            imageReader.execute {
                val bitmap = runCatching {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                        val w = info.size.width
                        val h = info.size.height
                        val ratio = max(w / 1920f, h / 1080f).coerceAtLeast(1f)
                        decoder.setTargetSize((w / ratio).roundToInt().coerceAtLeast(1),
                            (h / ratio).roundToInt().coerceAtLeast(1))
                    }
                }.getOrNull()
                host.runOnUiThread {
                    if (moving && generation == token && isAttachedToWindow) {
                        if (bitmap == null) setImageResource(photos[index % photos.size])
                        else setImageBitmap(bitmap)
                    }
                }
            }
        } else {
            val items = if (mode == 2) collection else photos
            setImageResource(items[index % items.size])
            caption?.text = credits[index % credits.size]
        }
        animate().cancel()
        scaleX = 1f
        scaleY = 1f
        if (host.prefs.getInt("motionMs", 150) > 0 && ValueAnimator.areAnimatorsEnabled()) {
            val target = if (host.prefs.getBoolean("lightweight", true)) 1.025f else 1.075f
            animate().scaleX(target).scaleY(target).setDuration(44_500L).start()
        }
        postDelayed(this, 45_000L)
    }
}

internal fun MainActivity.ambientScreen(): View {
    val mode = prefs.getInt("ambientMode", 1).coerceIn(ambientModes.indices)
    val page = FrameLayout(this).apply {
        setBackgroundColor(if (mode == 2) 0xff15161a.toInt() else Color.BLACK)
        isFocusable = true
        isFocusableInTouchMode = true
        isFocusedByDefault = true
        id = 19101
        contentDescription = "Интерьерный режим. Нажмите любую кнопку для выхода"
    }
    if (mode == 2) {
        val frame = page.putUi(FrameLayout(this).apply { setBackgroundColor(0xffe6dfd0.toInt()) },
            161, 52, 1598, 976)
        val caption = frame.putUi(uiText("", 31, centered = true).apply {
            setTextColor(0xff352e25.toInt())
            setShadowLayer(0f, 0f, 0f, 0)
        }, 42, 885, 1514, 69)
        frame.putUi(Slide(this, mode, caption), 69, 62, 1460, 789)
    } else if (mode != 0) page.addView(Slide(this, mode), -1, -1)
    if (mode == 0) {
        page.putUi(uiClock(196).apply { gravity = android.view.Gravity.CENTER }, 341, 353, 1238, 241)
        page.putUi(uiClock(47, "EEEE, d MMMM").apply { gravity = android.view.Gravity.CENTER },
            341, 598, 1238, 78)
    } else if (mode == 1) {
        page.putUi(uiClock(97), 79, 826, 478, 129)
        page.putUi(uiClock(36, "EEEE, d MMMM"), 81, 947, 825, 61)
    }
    val brightness = prefs.getInt("ambientBrightness", 75).coerceIn(20, 100)
    page.addView(View(this).apply {
        setBackgroundColor(Color.argb((100 - brightness) * 255 / 100, 0, 0, 0))
    }, -1, -1)
    return page
}
