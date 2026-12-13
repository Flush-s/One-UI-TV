package local.oneuitv

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.widget.EditText
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], qualifiers = "ru-rRU-w960dp-h540dp-land-xhdpi")
class LauncherTest {
    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(180, TimeUnit.MILLISECONDS)
    private fun activity() = Robolectric.buildActivity(MainActivity::class.java).setup().get()
    private fun MainActivity.button(id: Int) = requireNotNull(findViewById<View>(id)) { "Missing control " + id }
    private fun MainActivity.press(id: Int) {
        assertTrue(button(id).performClick())
        settle()
    }
    private fun MainActivity.focusId() = window.decorView.findFocus()?.id

    @Suppress("DEPRECATION")
    private fun MainActivity.populate() {
        val pm = shadowOf(packageManager)
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val labels = listOf("YouTube", "START", "КИОН", "VoKino", "VK Видео", "Google Play", "BB Racing",
            "User Center", "TCL Channel", "Quick Panel", "Руководство пользователя", "TV", "T-Solo",
            "Кино и ТВ") + (1..18).map { "App " + it }
        labels.forEachIndexed { index, label ->
            val id = "fixture.app" + index
            val info = ActivityInfo().apply {
                name = id + ".Main"
                packageName = id
                exported = true
                nonLocalizedLabel = label
                applicationInfo = ApplicationInfo().apply { packageName = id }
            }
            pm.addResolveInfoForIntent(query, ResolveInfo().apply {
                activityInfo = info
                nonLocalizedLabel = label
            })
        }
        repo.invalidate()
        refresh()
        settle()
    }

    private fun MainActivity.noMotion() {
        prefs.edit().putBoolean("lightweight", false).putInt("motionMs", 0).apply()
    }

    @Test fun keyboardFocusAndPress() {
        with(activity()) {
            noMotion()
            go("search")
            settle()
            fun fill(v: View) = (v.background.current as android.graphics.drawable.GradientDrawable).color!!.defaultColor
            for (id in listOf(1010, 1011, 1060, 1061, 1062)) {
                val key = button(id) as android.widget.TextView
                assertTrue(key.requestFocus())
                assertEquals(0xff102024.toInt(), key.currentTextColor)
                assertEquals(0xffa5f5df.toInt(), fill(key))
                assertEquals(1.12f, key.scaleX, .001f)
                key.isPressed = true
                assertEquals(android.graphics.Color.WHITE, fill(key))
                key.isPressed = false
                assertEquals(0xffa5f5df.toInt(), fill(key))
            }
            button(1010).requestFocus()
            press(1010)
            assertEquals("Й", (button(1000) as EditText).text.toString())
        }
    }

    @Test fun focusIsIndependentOfFilter() {
        with(activity()) {
            noMotion()
            populate()
            press(107)
            val all = button(202)
            for (i in 203..206) {
                val tab = button(i) as android.widget.TextView
                assertTrue(tab.requestFocus())
                assertTrue(all.isSelected)
                assertFalse(tab.isSelected)
                assertEquals(0xff102024.toInt(), tab.currentTextColor)
                assertEquals(1.08f, tab.scaleX, .001f)
            }
            press(203)
            assertTrue(button(203).isSelected)
            assertFalse(all.isSelected)
            val tile = button(210) as android.widget.FrameLayout
            tile.requestFocus()
            assertEquals(1.06f, tile.getChildAt(0).scaleX, .001f)
            assertTrue(tile.getChildAt(0).clipToOutline)
            val frame = tile.findViewWithTag<View>("tileFocus")!!
            assertEquals(View.VISIBLE, frame.visibility)
            val label = tile.getChildAt(1) as android.widget.TextView
            assertNull(label.background)
            assertEquals(android.graphics.Color.WHITE, label.currentTextColor)
            tile.isPressed = true
            assertEquals(1f, tile.getChildAt(0).scaleX, .001f)
            tile.isPressed = false
            assertEquals(1.06f, tile.getChildAt(0).scaleX, .001f)
            button(204).requestFocus()
            assertNotEquals(android.graphics.Color.WHITE, label.currentTextColor)
            assertNotEquals(View.VISIBLE, frame.visibility)
            assertEquals(1f, tile.getChildAt(0).scaleX, .001f)
        }
    }

    private fun MainActivity.tint(): Int =
        (button(android.R.id.content).foreground as? android.graphics.drawable.ColorDrawable)?.color ?: 0

    private fun MainActivity.adjustLevel(key: Int, times: Int = 1) {
        val slider = button(10021)
        assertTrue(slider.requestFocus())
        repeat(times) {
            assertTrue(slider.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key)))
            assertTrue(slider.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key)))
        }
        settle()
        assertEquals(10021, focusId())
    }

    @Test fun brightnessLimitsAndReset() {
        with(activity()) {
            noMotion()
            go("quick")
            settle()
            assertEquals(android.view.Gravity.FILL, button(android.R.id.content).foregroundGravity)
            assertEquals(0, tint())
            adjustLevel(KeyEvent.KEYCODE_DPAD_LEFT)
            val first = tint() ushr 24
            assertTrue(first > 0)
            adjustLevel(KeyEvent.KEYCODE_DPAD_LEFT, 20)
            assertEquals(5, prefs.getInt("brightness", -1))
            assertTrue((tint() ushr 24) in (first + 1)..254)
            adjustLevel(KeyEvent.KEYCODE_DPAD_RIGHT, 21)
            assertEquals(0, tint())
            press(10024)
            assertTrue(button(10021).performLongClick())
            settle()
            assertFalse(prefs.getBoolean("night", false))
            assertFalse(prefs.contains("brightness"))
            assertFalse(prefs.contains("nightBrightness"))
            assertEquals(0, tint())
            assertEquals(-1f, window.attributes.screenBrightness, .001f)
        }
    }

    @Test fun nightRestoresDayAcrossScreensAndRecreation() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val day: Int
        val night: Int
        with(controller.get()) {
            noMotion()
            go("quick")
            settle()
            adjustLevel(KeyEvent.KEYCODE_DPAD_LEFT, 5)
            day = tint()
            press(10024)
            val warm = tint()
            assertTrue((warm ushr 24) > (day ushr 24))
            assertTrue(android.graphics.Color.red(warm) > android.graphics.Color.blue(warm))
            adjustLevel(KeyEvent.KEYCODE_DPAD_LEFT, 2)
            night = tint()
            assertTrue((night ushr 24) > (warm ushr 24))
            assertEquals(75, prefs.getInt("brightness", -1))
            back()
            settle()
            assertEquals(night, tint())
        }
        controller.recreate()
        with(controller.get()) {
            settle()
            assertEquals(night, tint())
            go("quick")
            settle()
            press(10024)
            assertEquals(day, tint())
            press(10024)
            assertEquals(night, tint())
        }
    }

    @Test fun nightFocusOnHomeSearchAndPopup() {
        with(activity()) {
            noMotion()
            populate()
            go("quick")
            settle()
            press(10024)
            back()
            settle()
            val night = tint()
            val tile = button(110)
            assertTrue(tile.requestFocus())
            val halo = tile.findViewWithTag<View>("tileFocus")!!
            assertEquals(View.VISIBLE, halo.visibility)
            assertTrue(halo.alpha > 0f && halo.alpha < 1f)
            assertTrue(tile.performLongClick())
            settle()
            val popup = org.robolectric.shadows.ShadowDialog.getLatestDialog()
            val content = popup.findViewById<android.widget.FrameLayout>(android.R.id.content)!!
            val page = content.getChildAt(0) as android.widget.FrameLayout
            assertNull(page.foreground)
            val shade = page.getChildAt(1).foreground as android.graphics.drawable.GradientDrawable
            assertEquals(android.view.Gravity.FILL, page.getChildAt(1).foregroundGravity)
            assertEquals(night, shade.color!!.defaultColor)
            popup.dismiss()
            go("search")
            settle()
            (button(1000) as EditText).setText("YouTube")
            settle()
            val result = button(1080)
            assertTrue(result.requestFocus())
            assertEquals(View.VISIBLE, result.findViewWithTag<View>("tileFocus")!!.visibility)
            assertEquals(night, tint())
        }
    }

    @Test fun installedArtworkForPreviouslyReplacedIcons() {
        with(activity()) {
            // Android may copy ResolveInfo in transit. Exercise the exact catalog mapper directly.
            val loaded = mutableListOf<String>()
            for ((id, name) in listOf("ru.vokino.web.beta" to "VoKino Beta",
                "com.vectorunit.purple.googleplay" to "BB Racing", "fixture.incy" to "INCY")) {
                val info = object : ResolveInfo() {
                    override fun loadIcon(manager: android.content.pm.PackageManager): android.graphics.drawable.Drawable {
                        loaded.add(id)
                        return android.graphics.drawable.ColorDrawable(android.graphics.Color.YELLOW)
                    }
                }
                info.activityInfo = ActivityInfo().apply {
                    packageName = id
                    this.name = id + ".Main"
                    exported = true
                    applicationInfo = ApplicationInfo().apply { packageName = id }
                }
                info.nonLocalizedLabel = name
                val item = repo.resolveApp(info)
                assertEquals(id, item.id)
                assertNotNull(item.icon)
            }
            assertEquals(3, loaded.distinct().size)
        }
    }

    @Test fun homeIntentResetsNavigationAndBackStaysHome() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        with(controller.get()) {
            populate()
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(packageName)
            assertEquals(MainActivity::class.java.name, home.resolveActivity(packageManager)?.className)
            openCatalogForAdding()
            go("search")
            controller.newIntent(home)
            settle()
            assertFalse(adding)
            assertNotNull(button(110))
            back()
            assertFalse(isFinishing)
            assertNotNull(button(110))
            go("settings")
            back()
            assertNotNull(button(110))
        }
    }

    @Test fun threeRowsRenameAndFolderMembership() {
        with(activity()) {
            noMotion()
            populate()
            val pinned = repo.favorites().map { it.id }
            val favorite = repo.favorites().first()
            repo.rename(favorite, "  Мой   канал ")
            assertEquals("Мой канал", repo.favorites().first().label)
            assertEquals(pinned, repo.favorites().map { it.id })
            repo.rename(favorite, "")
            assertEquals(favorite.label, repo.favorites().first().label)
            repo.apps().filterNot { repo.isPinned(it.id) }.take(12).forEach { repo.togglePin(it) }
            prefs.edit().putInt("homeRows", 3).apply()
            refresh()
            settle()
            assertTrue(button(118).top > button(110).top)
            assertTrue(button(126).top > button(118).top)
            val first = repo.favorites()
            repo.createFolder(first[0], first[1])
            val group = repo.favorites().first()
            assertTrue(repo.addToFolder(first[2], group.id))
            assertFalse(repo.addToFolder(first[2], group.id))
            assertEquals(3, repo.folder(group.id).size)
            repo.dissolve(group.id)
            assertEquals(first.map { it.id }, repo.favorites().map { it.id })
        }
    }

    @Test fun screensAndReturn() {
        with(activity()) {
            populate()
            assertEquals(7, repo.favorites().size)
            assertNull(media())
            for (dest in listOf("brief","apps","settings","themes","performance","music","desktop",
                "remote","quick","edge","search","inputs","editor","hidden")) {
                val home = button(110)
                home.requestFocus()
                go(dest)
                settle()
                assertFalse(home.isAttachedToWindow)
                assertNotNull(dest, window.decorView.findFocus())
                back()
                settle()
                assertEquals(dest, 110, focusId())
            }
        }
    }

    @Test fun emptyLibraryAndOptionalMedia() {
        with(activity()) {
            settle()
            assertTrue(repo.favorites().isEmpty())
            assertNotNull(button(107))
            press(101)
            press(903)
            assertNull(media())
            val tab = button(435)
            assertTrue(tab.requestFocus())
            press(435)
            back()
            settle()
            assertEquals(435, focusId())
            back()
            settle()
            assertNotNull(button(903))
        }
    }

    @Test fun reversibleFiltering() {
        with(activity()) {
            populate()
            assertTrue(repo.hidden().size >= 6)
            val system = repo.hidden().single { it.label == "User Center" }
            assertFalse(repo.apps().contains(system))
            repo.restore(system)
            assertTrue(repo.apps().contains(system))
            repo.hide(system)
            assertFalse(repo.apps().contains(system))
            val first = repo.favorites().first()
            repo.hide(first)
            assertFalse(repo.isPinned(first.id))
            repo.restore(first)
            assertTrue(repo.apps().contains(first))
            assertTrue(repo.apps().any { it.label == "Кино и ТВ" })
        }
    }

    @Test fun favoritesPersistWithoutSlotLimit() {
        with(activity()) {
            populate()
            val original = repo.favorites()
            repo.apps().filterNot { repo.isPinned(it.id) }.take(8).forEach { repo.togglePin(it) }
            val saved = repo.favorites().map { it.id }
            assertEquals(15, saved.size)
            assertEquals(original, repo.favorites().take(7))
            repo.move(saved.first(), 1)
            assertEquals(saved.first(), repo.favorites()[1].id)
            repo.cancelMoves()
            assertEquals(saved, repo.favorites().map { it.id })
            repo.removeDraft(saved.first())
            assertFalse(repo.isPinned(saved.first()))
            repo.cancelMoves()
            assertTrue(repo.isPinned(saved.first()))
            repo.move(saved.last(), -1)
            repo.commitMoves()
            assertEquals(saved.last(), AppRepository(this).favorites()[13].id)
            repeat(2) { repo.togglePin(original.first()) }
            assertEquals(15, repo.favorites().distinctBy { it.id }.size)
        }
    }

    @Test fun editCancelAndMissingApps() {
        with(activity()) {
            populate()
            val old = repo.favorites().map { it.id }
            val extra = repo.apps().first { it.id !in old }
            go("editor")
            press(1507)
            pinFromCatalog(extra)
            settle()
            assertTrue(repo.isPinned(extra.id))
            back()
            assertEquals(old, repo.favorites().map { it.id })
            prefs.edit().putString("pins", (old + "missing.app" + "@folder17").joinToString(","))
                .putString("@folder17", "offline.a,offline.b").apply()
            go("editor")
            repo.move(old.first(), 1)
            press(1500)
            assertTrue(repo.isPinned("missing.app"))
            assertTrue(repo.isPinned("offline.a"))
            assertEquals(old.first(), repo.favorites()[1].id)
        }
    }

    @Test fun popupAndRealKeyEvents() {
        with(activity()) {
            populate()
            val first = button(110)
            first.requestFocus()
            assertTrue(first.performLongClick())
            settle()
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
            assertTrue(dialog.isShowing)
            dialog.findViewById<View>(1401)!!.performClick()
            settle()
            val before = repo.favorites().first()
            val tile = button(1510)
            assertTrue(tile.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT)))
            settle()
            assertEquals(before.id, repo.favorites()[1].id)
            back()
            assertEquals(before.id, repo.favorites().first().id)
        }
    }

    @Test fun folderRoundTrip() {
        with(activity()) {
            populate()
            val original = repo.favorites()
            repo.createFolder(original[0], original[1])
            val group = repo.favorites().first()
            assertTrue(group.id.startsWith("@folder"))
            assertEquals(original.take(2), repo.folder(group.id))
            launch(group)
            settle()
            assertNotNull(focusId())
            back()
            repo.dissolve(group.id)
            assertEquals(original, repo.favorites())
        }
    }

    @Test fun searchAndRemote() {
        with(activity()) {
            populate()
            press(104)
            val field = findViewById<EditText>(1000)!!
            field.setText("нет_такой_программы")
            settle()
            field.setText("Ки")
            settle()
            assertNotNull(window.decorView.findFocus())
            back()
            settle()
            onKeyDown(KeyEvent.KEYCODE_MENU, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU))
            settle()
            assertNotNull(button(9100))
            back()
            press(106)
            assertNotNull(button(210))
        }
    }

    @Test fun settingsAndThemes() {
        with(activity()) {
            populate()
            press(103)
            press(551)
            assertFalse(prefs.getBoolean("clock", true))
            back()
            go("themes")
            press(1101)
            assertEquals("north", prefs.getString("theme", ""))
            press(1112)
            assertEquals(uiAccents[2], accent())
            press(1122)
            assertEquals(2, prefs.getInt("iconSize", -1))
            back()
            go("performance")
            press(620)
            assertFalse(prefs.getBoolean("lightweight", true))
        }
    }
}
