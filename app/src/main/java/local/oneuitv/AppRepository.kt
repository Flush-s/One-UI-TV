package local.oneuitv

import android.content.Intent
import android.app.ActivityOptions
import android.graphics.drawable.Drawable

class TvApp(val id: String, val label: String, private val explicitIcon: Drawable?,
            private val loadIcon: (() -> Drawable?)? = null, internal val originalLabel: String = label) {
    val icon: Drawable? get() = explicitIcon ?: loadIcon?.invoke()
}

class AppRepository(private val a: MainActivity) {
    private val pm = a.packageManager
    private val prefs = a.prefs
    private var catalog: List<TvApp>? = null
    private var draft: List<String>? = null
    private val defaults = listOf("YouTube", "START", "КИОН", "VoKino", "VK Видео", "Google Play", "BB Racing")
    private val labels = mapOf(
        "com.google.android.youtube.tv" to "YouTube",
        "ru.start.androidmobile" to "START",
        "ru.mts.mtstv" to "КИОН",
        "ru.vokino.web.beta" to "VoKino",
        "com.android.vending" to "Google Play",
        "com.vectorunit.purple.googleplay" to "BB Racing",
        "com.vk.tv" to "VK Видео",
        "com.vk.tv.video" to "VK Видео"
    )

    private var sequence = 0

    private val cache = LauncherCache(a)
    val iconBytes get() = cache.bytes
    fun trimIcons() = cache.clear()
    fun invalidate() { catalog = null; trimIcons() }

    fun refreshPackages() {
        runCatching { pm.getChangedPackages(sequence) }.onSuccess { changes ->
            if (changes != null) {
                sequence = changes.sequenceNumber
                if (changes.packageNames.isNotEmpty()) {
                    changes.packageNames.forEach(cache::remove)
                    catalog = null
                }
            }
        }.onFailure { invalidate() }
    }

    @Suppress("DEPRECATION")
    private fun all(): List<TvApp> = catalog ?: listOf(
        Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER
    ).flatMap { category ->
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0)
    }.filter { it.activityInfo.exported && it.activityInfo.packageName != a.packageName }
        .distinctBy { it.activityInfo.packageName }
        .map(::resolveApp).sortedWith(compareBy<TvApp> {
            (defaults + listOf("Кино и ТВ")).indexOf(it.originalLabel).let { pos ->
                when (pos) { -1 -> 99; 7 -> 5; else -> if (pos >= 5) pos + 1 else pos }
            }
        }.thenBy { it.label.lowercase() }).also { catalog = it }

    internal fun resolveApp(result: android.content.pm.ResolveInfo): TvApp {
        val id = result.activityInfo.packageName
        val raw = runCatching { result.loadLabel(pm).toString().trim() }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: id
        val label = labels[id] ?: when (raw.lowercase()) {
            "vk видео", "vk video", "vk видео для тв" -> "VK Видео"
            "bb racing", "beach buggy racing" -> "BB Racing"
            else -> raw
        }
        val name = prefs.getString("alias.$id", null) ?: label
        return TvApp(id, name, null, { cache.load(result) }, label)
    }

    private fun excluded(app: TvApp): Boolean {
        val label = app.originalLabel.lowercase()
        val byDefault = app.id in setOf("local.oneuitv", "com.android.tv.settings",
            "com.google.android.play.games", "com.google.android.videos",
            "com.google.android.apps.tv.launcherx", "com.android.tv") ||
            label.startsWith("tcl ") || label.startsWith("руководств") ||
            label.startsWith("средства об") || label in setOf(
                "user center", "user agent", "quick panel", "t-solo", "tv", "тв",
                "настройки", "settings", "play игры", "play games", "play фильмы",
                "центр пользователя", "user manual", "safety guard")
        return prefs.getBoolean("hide." + app.id, byDefault)
    }

    fun apps() = all().filterNot(::excluded)
    fun hidden() = all().filter(::excluded)
    fun restore(app: TvApp) = prefs.edit().putBoolean("hide." + app.id, false).apply()
    fun hide(app: TvApp) {
        remove(app.id)
        prefs.edit().putBoolean("hide." + app.id, true).apply()
    }

    // Package names cannot contain commas. Keep order independent of the catalog sort.
    private fun entries(key: String) = prefs.getString(key, "").orEmpty()
        .split(',').filter(String::isNotBlank).distinct()

    private fun order(): List<String> {
        draft?.let { return it }
        if (prefs.contains("pins")) return entries("pins")
        val installed = apps()
        val legacy = (0..3).mapNotNull { prefs.getString("pin_" + it, null) }
        return if (legacy.isNotEmpty()) legacy.distinct()
            else defaults.mapNotNull { label -> installed.find { it.originalLabel == label }?.id }
    }

    private fun save(ids: List<String>) {
        draft = null
        prefs.edit().putString("pins", ids.distinct().joinToString(",")).apply()
    }

    fun folder(id: String): List<TvApp> {
        val visible = apps().associateBy { it.id }
        return entries(id).mapNotNull(visible::get)
    }

    fun favorites(): List<TvApp> {
        val visible = apps().associateBy { it.id }
        return order().mapNotNull { id ->
            if (!id.startsWith("@folder")) visible[id]
            else if (folder(id).isEmpty()) null
            else TvApp(id, prefs.getString("alias.$id", null) ?: "Папка " + id.removePrefix("@folder"),
                a.getDrawable(R.drawable.folder_tile))
        }
    }

    fun isPinned(id: String) = order().any { it == id || (it.startsWith("@folder") && id in entries(it)) }

    private fun remove(id: String) {
        val next = order().flatMap { key ->
            when {
                key == id -> emptyList()
                key.startsWith("@folder") && id in entries(key) -> {
                    val rest = entries(key) - id
                    if (rest.size >= 2) {
                        prefs.edit().putString(key, rest.joinToString(",")).apply()
                        listOf(key)
                    } else {
                        prefs.edit().remove(key).remove("alias.$key").apply()
                        rest
                    }
                }
                else -> listOf(key)
            }
        }
        save(next)
    }

    fun togglePin(app: TvApp) {
        if (isPinned(app.id)) remove(app.id)
        else if (apps().any { it.id == app.id }) {
            val next = order() + app.id
            if (draft != null) draft = next else save(next)
        }
    }

    fun beginMoves() { draft = order() }

    fun move(id: String, delta: Int) {
        val visible = favorites().map { it.id }.toMutableList()
        val index = visible.indexOf(id)
        if (index < 0 || index + delta !in visible.indices) return
        visible.removeAt(index)
        visible.add(index + delta, id)
        val visibleIds = visible.toSet()
        val reordered = visible.iterator()
        draft = order().map { if (it in visibleIds) reordered.next() else it }
    }

    fun removeDraft(id: String) {
        draft = order().flatMap { item ->
            when {
                item != id -> listOf(item)
                item.startsWith("@folder") -> entries(item)
                else -> emptyList()
            }
        }
    }

    fun commitMoves() {
        val edited = draft ?: return
        val changes = prefs.edit()
        entries("pins").filter { it.startsWith("@folder") && it !in edited }
            .forEach { changes.remove(it).remove("alias.$it") }
        changes.putString("pins", edited.distinct().joinToString(",")).apply()
        draft = null
    }
    fun cancelMoves() { draft = null }

    fun createFolder(first: TvApp, second: TvApp) {
        val pair = listOf(first.id, second.id)
        if (first.id == second.id || !apps().map { it.id }.containsAll(pair)) return
        val ids = order()
        if (ids.filter { it.startsWith("@folder") }.any { entries(it).any(pair::contains) }) {
            a.message("Сначала расформируйте прежнюю папку")
            return
        }
        val key = generateSequence(1) { it + 1 }.map { "@folder" + it }.first { it !in ids }
        val next = (ids - pair.toSet()).toMutableList()
        val pos = ids.takeWhile { it != first.id }.count { it != second.id }
        next.add(pos.coerceAtMost(next.size), key)
        prefs.edit().remove("alias.$key").putString(key, pair.joinToString(",")).apply()
        save(next)
    }

    fun dissolve(id: String) {
        if (!id.startsWith("@folder")) return
        save(order().flatMap { if (it == id) entries(id) else listOf(it) })
        prefs.edit().remove(id).remove("alias.$id").apply()
    }

    fun rename(app: TvApp, name: String) {
        val cleaned = name.trim().replace(Regex("\\s+"), " ").take(40)
        prefs.edit().putString("alias.${app.id}", cleaned.ifBlank { null }).apply()
        catalog = null
    }

    fun addToFolder(app: TvApp, folderId: String): Boolean {
        val ids = order()
        if (app.id.startsWith("@") || folderId !in ids || !folderId.startsWith("@folder") ||
            apps().none { it.id == app.id } || ids.any { it.startsWith("@folder") && app.id in entries(it) }) return false
        prefs.edit().putString(folderId, (entries(folderId) + app.id).joinToString(","))
            .putString("pins", (ids - app.id).joinToString(",")).apply()
        return true
    }

    fun launch(app: TvApp) {
        if (app.id == a.packageName || app.id.startsWith("@")) return
        runCatching {
            val intent = pm.getLeanbackLaunchIntentForPackage(app.id)
                ?: pm.getLaunchIntentForPackage(app.id)
                ?: return a.message("Приложение «" + app.label + "» недоступно")
            val source = a.currentFocus
            if (source != null && source.width > 0 && prefs.getInt("motionMs", 150) > 0 &&
                android.animation.ValueAnimator.areAnimatorsEnabled()) {
                val options = ActivityOptions.makeScaleUpAnimation(source, 0, 0, source.width, source.height)
                a.startActivity(intent, options.toBundle())
            } else a.startActivity(intent)
        }.onFailure {
            invalidate()
            a.message("Не удалось открыть «" + app.label + "»")
        }
    }
}
