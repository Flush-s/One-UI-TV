package local.oneuitv

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.tv.TvContract
import android.net.Uri
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.view.View
import java.util.concurrent.Executors

private const val VOKINO = "ru.vokino.web.beta"
private val historyWorker = Executors.newSingleThreadExecutor()

internal data class VoKinoCard(val title: String, val episode: String, val percent: Int,
                               val poster: Bitmap?, val intent: Intent)

// Only retain a view action addressed to this installation. A provider-supplied
// Intent must never pass its grants, selector or nested extras to another app.
internal fun safeVoKinoIntent(raw: String): Intent? = runCatching {
    val source = Intent.parseUri(raw, Intent.URI_INTENT_SCHEME)
    if (source.selector != null || source.action != Intent.ACTION_VIEW ||
        source.`package`?.let { it != VOKINO } == true ||
        source.component?.packageName?.let { it != VOKINO } == true) return null
    val uri = source.data ?: return null
    if (uri.scheme.isNullOrBlank() || uri.scheme?.lowercase() in
        setOf("file", "content", "javascript", "data", "intent", "android.resource")) return null
    Intent(Intent.ACTION_VIEW, uri).setPackage(VOKINO).setComponent(source.component)
}.getOrNull()

private fun MainActivity.localPoster(raw: String?): Bitmap? = runCatching {
    val uri = Uri.parse(raw ?: return null)
    val authority = uri.authority ?: return null
    val owner = when (uri.scheme) {
        "android.resource" -> authority
        "content" -> packageManager.resolveContentProvider(authority, 0)?.packageName
        else -> null
    }
    if (owner != VOKINO) return null
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
        val longest = maxOf(info.size.width, info.size.height)
        decoder.setTargetSampleSize(((longest + 319) / 320).coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
}.getOrNull()

private fun MainActivity.findVoKino(signal: CancellationSignal): List<VoKinoCard> {
    val cards = linkedMapOf<String, VoKinoCard>()
    val columns = arrayOf("package_name", "title", "season_display_number", "episode_display_number",
        "last_playback_position_millis", "duration_millis", "intent_uri", "poster_art_uri")
    val watch = TvContract.WatchNextPrograms.CONTENT_URI
    for (table in listOf(watch, TvContract.PreviewPrograms.CONTENT_URI)) {
        if (signal.isCanceled || cards.size >= 8) break
        // A stock TV provider may expose only the calling app's records. An
        // empty or inaccessible feed is normal and never replaced with samples.
        runCatching {
            val projection = if (table == watch) columns + "watch_next_type" else columns
            val uri = table.buildUpon().appendQueryParameter("package", VOKINO).build()
            val sort = if (table == watch) "last_engagement_time_utc_millis DESC" else null
            contentResolver.query(uri, projection, null, null, sort, signal)?.use { cursor ->
                while (!signal.isCanceled && cards.size < 8 && cursor.moveToNext()) {
                    if (cursor.getString(0) != VOKINO) continue
                    if (table == watch && cursor.getInt(8) != TvContract.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE) continue
                    val title = cursor.getString(1)?.trim()?.takeIf(String::isNotEmpty) ?: continue
                    val elapsed = cursor.getLong(4)
                    val duration = cursor.getLong(5)
                    if (elapsed <= 0 || elapsed >= duration) continue
                    val intent = safeVoKinoIntent(cursor.getString(6) ?: continue) ?: continue
                    val target = intent.resolveActivityInfo(packageManager, 0) ?: continue
                    if (target.packageName != VOKINO || !target.exported) continue
                    val key = intent.dataString ?: continue
                    if (key in cards) continue
                    val episode = listOfNotNull(
                        cursor.getString(2)?.takeIf(String::isNotBlank)?.let { "Сезон $it" },
                        cursor.getString(3)?.takeIf(String::isNotBlank)?.let { "Серия $it" }
                    ).joinToString(" · ")
                    cards[key] = VoKinoCard(title, episode, (100.0 * elapsed / duration).toInt().coerceIn(1, 99),
                        localPoster(cursor.getString(7)), intent)
                }
            }
        }
    }
    return cards.values.toList()
}

internal fun MainActivity.loadVoKino(host: View, onLoaded: (List<VoKinoCard>) -> Unit) {
    if (repo.apps().none { it.id == VOKINO }) {
        onLoaded(emptyList())
        return
    }
    val signal = CancellationSignal()
    val main = Handler(Looper.getMainLooper())
    host.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            v.removeOnAttachStateChangeListener(this)
            signal.cancel()
        }
    })
    host.post {
        if (!signal.isCanceled) historyWorker.execute {
            val result = findVoKino(signal)
            main.post {
                if (!signal.isCanceled && host.isAttachedToWindow && !isDestroyed) onLoaded(result)
            }
        }
    }
}

internal fun MainActivity.openVoKino(card: VoKinoCard) {
    runCatching {
        val target = card.intent.resolveActivityInfo(packageManager, 0)
        check(target?.packageName == VOKINO && target.exported)
        startActivity(card.intent)
    }.onFailure { message("Продолжение просмотра недоступно в VoKino") }
}
