package local.oneuitv

import android.os.Looper
import android.view.KeyEvent
import android.view.View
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
class LauncherV3Test {
    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(230, TimeUnit.MILLISECONDS)
    private fun app() = Robolectric.buildActivity(MainActivity::class.java).setup().get().apply {
        prefs.edit().putInt("motionMs", 0).apply()
        settle()
    }
    private fun MainActivity.tap(id: Int) {
        val view = requireNotNull(findViewById<View>(id)) { "Missing $id" }
        assertTrue(view.requestFocus())
        assertTrue(view.performClick())
        settle()
    }

    @Test fun settingsAndPanelCommands() {
        val open = android.content.Intent("android.app.action.OPEN_NOTIFICATION_HANDLER_PANEL")
        val toggle = android.content.Intent("android.app.action.TOGGLE_NOTIFICATION_HANDLER_PANEL")
        val controller = Robolectric.buildActivity(MainActivity::class.java, open).setup()
        with(controller.get()) {
            settle()
            assertNotNull(findViewById<View>(10021))
            controller.newIntent(open)
            controller.newIntent(toggle)
            settle()
            assertNull(findViewById<View>(10021))
            go("care")
            for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP))
                assertTrue(dispatchKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_SETTINGS)))
            settle()
            assertNotNull(findViewById<View>(10021))
            back()
            settle()
            assertNotNull(findViewById<View>(6300))
            back()
            val menu = KeyEvent.KEYCODE_MENU
            dispatchKeyEvent(KeyEvent(100L, 100L, KeyEvent.ACTION_DOWN, menu, 0))
            dispatchKeyEvent(KeyEvent(100L, 2100L, KeyEvent.ACTION_UP, menu, 0))
            settle()
            assertNotNull(findViewById<View>(10021))
        }
    }

    @Test fun longListClipsBetweenHeaderAndActions() {
        with(app()) {
            go("care")
            settle()
            val root = window.decorView
            val viewport = root.findViewWithTag<View>("careViewport")!!
            val scroll = root.findViewWithTag<android.widget.ScrollView>("careScroll")!!
            val list = root.findViewWithTag<android.widget.LinearLayout>("careList")!!
            list.removeAllViews()
            repeat(14) { list.addView(uiOption("Приложение $it", 6310 + it, 819) {}, -1, px(104)) }
            settle()
            scroll.scrollTo(0, px(200))
            settle()
            assertTrue(scroll.scrollY > 0)
            assertTrue(viewport.height > 0)
            assertEquals(android.graphics.Rect(0, 0, viewport.width, viewport.height), viewport.clipBounds)
            assertTrue(viewport.top > px(154))
            assertTrue(viewport.bottom < findViewById<View>(6301)!!.top)
        }
    }

    @Test fun scheduleBoundariesAndManualOverride() {
        assertTrue(inNightRange(1320, 1320, 420))
        assertTrue(inNightRange(419, 1320, 420))
        assertFalse(inNightRange(420, 1320, 420))
        assertFalse(inNightRange(1319, 1320, 420))
        assertTrue(inNightRange(600, 580, 610))
        with(app()) {
            go("schedule")
            settle()
            tap(16200)
            assertEquals(nightPeriod(), prefs.getBoolean("night", false))
            val manual = !nightPeriod()
            prefs.edit().putBoolean("night", manual).apply()
            assertFalse(syncNight())
            assertEquals(manual, prefs.getBoolean("night", false))
            tap(16201)
            assertEquals(1335, prefs.getInt("nightStart", -1))
            tap(16203)
            assertEquals("graphite", prefs.getString("nightTheme", ""))
        }
    }

    @Test fun screensAndTimerCancel() {
        with(app()) {
            go("quick")
            settle()
            tap(10025)
            tap(16100)
            assertTrue(timerText().startsWith("15:") || timerText().startsWith("14:"))
            tap(10025)
            tap(16106)
            assertEquals("", timerText())
            tap(10026)
            tap(16204)
            assertTrue(prefs.getBoolean("idleDim", false))
            back()
            settle()
            tap(10023)
            assertEquals("north", prefs.getString("theme", ""))
        }
    }

    @Test fun timerExpiresInLauncherAndConsumesWakeKey() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        controller.windowFocusChanged(true)
        with(controller.get()) {
            assertTrue(hasWindowFocus())
            setSleepTimer(15)
            prefs.edit().putLong("sleepEnd", android.os.SystemClock.elapsedRealtime() + 1500L).apply()
            syncSleepTimer()
            shadowOf(Looper.getMainLooper()).idleFor(1800, TimeUnit.MILLISECONDS)
            assertEquals(0L, sleepDeadline())
            assertNull(findViewById<View>(107))
            for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP))
                assertTrue(dispatchKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_DPAD_CENTER)))
            settle()
            assertNotNull(findViewById<View>(107))
            assertNull(findViewById<View>(202))
        }
    }

    @Test fun lowMemoryKeepsFavoritesAndNavigation() {
        with(app()) {
            val saved = repo.favorites().map { it.id }
            onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
            assertTrue(constrained)
            assertEquals(0, repo.iconBytes)
            assertEquals(saved, repo.favorites().map { it.id })
            tap(103)
            tap(516)
            tap(610)
            assertNotNull(findViewById<View>(19200))
        }
    }

    @Test fun stylesRotationAmbientAndWake() {
        with(app()) {
            go("personal")
            settle()
            for (i in 1..5) {
                tap(19200)
                assertEquals(i % 5, prefs.getInt("clockStyle", -1))
            }
            tap(19201)
            assertEquals(2, prefs.getInt("homeRows", 0))
            tap(19202)
            prefs.edit().putLong("wallpaperAt", System.currentTimeMillis() - 901000).apply()
            assertEquals("north", wallpaperKey())
            assertEquals("north", wallpaperKey())
            tap(19203)
            assertEquals(90, prefs.getInt("glassOpacity", 0))
            tap(19205)
            assertEquals(5, prefs.getInt("ambientMinutes", 0))
            for (i in 0..2) {
                tap(19204)
                tap(19208)
                assertNotNull(findViewById<View>(19101))
                for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP))
                    assertTrue(dispatchKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_DPAD_CENTER)))
                settle()
                assertNotNull(findViewById<View>(19208))
            }
        }
    }

    @Test fun careDiagnosticsAndReturn() {
        with(app()) {
            go("care")
            settle()
            tap(6300)
            assertEquals(0, repo.iconBytes)
            tap(6303)
            tap(6303)
            shadowOf(Looper.getMainLooper()).idleFor(3250, TimeUnit.MILLISECONDS)
            tap(6302)
            assertNotNull(findViewById<View>(620))
            back()
            settle()
            assertEquals(6302, window.decorView.findFocus()?.id)
        }
    }

    @Test fun onlySafeVoKinoLinksAndNoFakeHistory() {
        assertNull(safeVoKinoIntent("file:///private"))
        assertNull(safeVoKinoIntent("intent://x#Intent;scheme=https;package=another.app;end"))
        val safe = requireNotNull(safeVoKinoIntent("https://example.test/series"))
        assertEquals("ru.vokino.web.beta", safe.`package`)
        assertEquals(0, safe.flags)
        assertNull(app().findViewById<View>(16300))
    }
}
