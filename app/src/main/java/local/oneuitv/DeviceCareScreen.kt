package local.oneuitv

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Intent
import android.graphics.Rect
import android.os.Process
import android.os.storage.StorageManager
import android.provider.Settings
import android.text.format.Formatter
import android.view.Choreographer
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

private val storageWorker = Executors.newSingleThreadExecutor()
private const val APP_ROW_WIDTH = 819
private const val APP_ROW_HEIGHT = 92
private const val APP_ROW_GAP = 6
private const val APP_ROW_INSET = 15

private fun MainActivity.sizeText(bytes: Long) = Formatter.formatShortFileSize(this, bytes)

private fun MainActivity.measureFrames(status: TextView) {
    val clock = Choreographer.getInstance()
    if (status.tag != null) return
    status.text = "Измерение за 3 секунды…"
    val sample = object : Choreographer.FrameCallback {
        var first = 0L
        var frames = 0
        var previous = 0L
        var longest = 0L
        override fun doFrame(time: Long) {
            if (!status.isShown || !status.isAttachedToWindow || isDestroyed) {
                status.tag = null
                status.text = "Измерение остановлено"
                return
            }
            if (first == 0L) first = time else {
                frames++
                longest = maxOf(longest, time - previous)
            }
            previous = time
            val elapsed = time - first
            if (elapsed < 3_000_000_000L) clock.postFrameCallback(this) else {
                status.tag = null
                val rate = (1e9 * frames / elapsed).roundToInt()
                status.text = "$rate тактов/с  ·  макс. интервал ${longest / 1_000_000} мс"
            }
        }
    }
    status.tag = sample
    clock.postFrameCallback(sample)
}

private fun MainActivity.hasStatsAccess() = runCatching {
    getSystemService(AppOpsManager::class.java)?.unsafeCheckOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED
}.getOrDefault(false)

private data class AppSpace(val app: TvApp, val bytes: Long, val cache: Long)

private fun MainActivity.largestApps(list: LinearLayout, status: TextView) {
    val apps = repo.apps()
    val canceled = AtomicBoolean()
    list.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            canceled.set(true)
            v.removeOnAttachStateChangeListener(this)
        }
    })
    list.post {
        storageWorker.execute {
            val manager = getSystemService(StorageStatsManager::class.java)
            val sizes = apps.mapNotNull { app ->
                if (canceled.get()) return@execute
                runCatching {
                    val uuid = packageManager.getApplicationInfo(app.id, 0).storageUuid ?: StorageManager.UUID_DEFAULT
                    val stats = manager?.queryStatsForPackage(uuid, app.id, Process.myUserHandle())
                        ?: return@runCatching null
                    // dataBytes already includes the app's cache.
                    AppSpace(app, stats.appBytes + stats.dataBytes, stats.cacheBytes)
                }.getOrNull()
            }.sortedByDescending { it.bytes }
            if (canceled.get()) return@execute
            runOnUiThread {
                if (!list.isAttachedToWindow || canceled.get()) return@runOnUiThread
                status.text = if (sizes.isEmpty()) "Размеры недоступны на этом ТВ"
                    else "Из каталога  ·  размер с данными и кешем"
                sizes.forEachIndexed { index, space ->
                    val row = uiOption(space.app.label, 6310 + index, APP_ROW_WIDTH, value = sizeText(space.bytes)) {
                        appDetails(space.app, cache = true)
                    }
                    row.contentDescription = "${space.app.label}, ${sizeText(space.bytes)}, кеш ${sizeText(space.cache)}"
                    list.addView(row, LinearLayout.LayoutParams(-1, px(APP_ROW_HEIGHT)).apply {
                        topMargin = px(APP_ROW_GAP)
                        bottomMargin = px(APP_ROW_GAP)
                    })
                }
            }
        }
    }
}

internal fun MainActivity.careScreen(): View {
    val page = uiPage("Обслуживание ТВ")
    val disk = TvStorage(this)
    val memory = ActivityManager.MemoryInfo()
    getSystemService(ActivityManager::class.java)?.getMemoryInfo(memory)
    val runtime = Runtime.getRuntime()
    val card = page.putUi(uiBox().apply { background = glass(56) }, 63, 180, 875, 842)
    card.putUi(uiText("Хранилище", 49, true), 48, 25, 767, 73)
    card.putUi(uiText("Свободно ${disk.free} из ${disk.total}", 35), 48, 102, 785, 52)
    val meter = card.putUi(uiBox().apply { background = glass(16) }, 48, 178, 775, 30)
    val color = if (disk.lowSpace) 0xffffb899.toInt() else accent()
    meter.putUi(View(this).apply { background = glass(16, color, color, 0) },
        0, 0, (775 * (1f - disk.freeRatio)).roundToInt(), 30)
    card.putUi(uiText(if (disk.lowSpace) "Мало места — проверьте приложения" else "Занято ${((1f - disk.freeRatio) * 100).roundToInt()}%",
        33).apply { setTextColor(color) }, 48, 214, 790, 58)
    card.putUi(uiText("Оперативная память", 46, true), 48, 302, 770, 73)
    val available = if (memory.totalMem > 0) "Доступно ${sizeText(memory.availMem)} из ${sizeText(memory.totalMem)}"
        else "Данные недоступны"
    card.putUi(uiText(available, 36), 48, 379, 775, 58)
    card.putUi(uiText("Память Java  ·  ${sizeText(runtime.totalMemory() - runtime.freeMemory())}", 34),
        48, 447, 778, 56)
    val cache = card.putUi(uiOption("Очистить кеш иконок", 6300, 802, value = sizeText(repo.iconBytes.toLong())) {
        repo.trimIcons()
        message("Кеш иконок очищен")
        refresh()
    }, 33, 522, 802, 92)
    cache.isFocusedByDefault = true
    val frameStats = card.putUi(uiText("Интервалы кадров интерфейса", 31), 48, 715, 774, 66)
    card.putUi(uiOption("Проверить плавность", 6303, 802) {
        measureFrames(frameStats)
    }, 33, 617, 802, 92)

    val panel = page.putUi(uiBox().apply { background = glass(56) }, 974, 180, 881, 842)
    panel.putUi(uiText("Приложения", 49, true), 48, 25, 767, 73)
    val access = hasStatsAccess()
    val status = panel.putUi(uiText(if (access) "Проверка размеров…" else "Для размеров нужен доступ к статистике", 34),
        48, 98, 785, 56)
    // uiBox permits focus glows to extend outside its children. The list needs a
    // stationary clipping rectangle even while its ScrollView moves underneath.
    val viewport = panel.putUi(FrameLayout(this).apply {
        tag = "careViewport"
        clipChildren = true
        addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            view.clipBounds = Rect(0, 0, view.width, view.height)
        }
    }, 16, 174, APP_ROW_WIDTH + 2 * APP_ROW_INSET, 4 * (APP_ROW_HEIGHT + 2 * APP_ROW_GAP))
    val scroller = ScrollView(this).apply {
        tag = "careScroll"
        isFocusable = false
        isVerticalScrollBarEnabled = true
        overScrollMode = View.OVER_SCROLL_NEVER
        setFadingEdgeLength(0)
    }
    viewport.addView(scroller, -1, -1)
    val list = LinearLayout(this).apply {
        tag = "careList"
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        clipToPadding = false
        setPadding(px(APP_ROW_INSET), 0, px(APP_ROW_INSET), 0)
    }
    scroller.addView(list, -1, -2)
    if (access) largestApps(list, status)
    else {
        val note = uiText("Без разрешения Android показывает размеры\nв системном разделе «Приложения».\n\nРазрешение можно отозвать в настройках.\nИстория запуска не считывается.", 32).apply {
            setSingleLine(false)
            maxLines = 7
            setPadding(px(20), 0, px(10), 0)
        }
        list.addView(note, -1, px(400))
    }
    separator(panel, 42, 612, 794)
    panel.putUi(uiOption(if (access) "Управление приложениями" else "Доступ к статистике", 6301, 819) {
        if (access) settings(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)
        else runCatching { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            .onFailure { settings(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS) }
    }, 30, 620, 819, 92)
    panel.putUi(uiOption("Настроить эффекты", 6302, 819) { go("performance") }, 30, 718, 819, 92)
    return page
}
