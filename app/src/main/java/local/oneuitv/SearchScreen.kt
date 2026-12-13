package local.oneuitv

import android.content.Intent
import android.graphics.Color
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.InputFilter
import android.text.TextWatcher
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.widget.EditText
import java.util.WeakHashMap

private class SearchState(var query: String = "", var layout: Int = 0, var offset: Int = 0)
private val searches = WeakHashMap<MainActivity, SearchState>()

@Suppress("DEPRECATION")
fun MainActivity.searchScreen(): View {
    val page = uiPage("Поиск")
    val state = searches.getOrPut(this) { SearchState() }
    val field = page.putUi(uiBox().apply { background = glass(75) }, 53, 198, 1814, 139)
    field.putUi(uiIcon("search", 65), 53, 37, 65, 65)
    val input = field.putUi(EditText(this).apply {
        id = 1000
        setSingleLine()
        showSoftInputOnFocus = false
        filters = arrayOf(InputFilter.LengthFilter(100))
        hint = "Название приложения"
        setHintTextColor(0xaaffffff.toInt())
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, px(60).toFloat())
        background = null
        setText(state.query)
        setSelection(length())
    }, 144, 9, 1491, 120)
    focusTile(input, 52, 1f)
    val mic = field.putUi(uiIconButton("mic", 1001) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
        runCatching { startActivityForResult(intent, 10100) }
            .onFailure { message("Голосовой поиск недоступен. Используйте клавиатуру") }
    }, 1673, 21, 96, 96)
    mic.background = null
    val keyboard = page.putUi(uiBox(), 52, 535, 1092, 472)
    page.putUi(uiText(if (adding) "В избранное" else "Приложения", 48), 1198, 456, 666, 75)
    val results = page.putUi(uiBox(), 1199, 562, 666, 478)
    val apps = repo.apps()
    fun update(focus: Int? = null) {
        val found = apps.filter { it.label.contains(state.query.trim(), true) }
        results.removeAllViews()
        if (found.isEmpty()) {
            results.putUi(uiText("Ничего не найдено", 41), 12, 0, 635, 123)
            return
        }
        state.offset = state.offset.coerceIn(0, (found.size - 3).coerceAtLeast(0))
        found.drop(state.offset).take(3).forEachIndexed { index, app ->
            val item = results.putUi(uiBox().apply { background = glass(38) }, 0, 154 * index, 666, 139)
            item.putUi(appIcon(app, 110), 23, 14, 110, 110)
            item.putUi(uiText(app.label, 42), 173, 0, 472, 139)
            item.contentDescription = app.label
            uiButton(item, 1080 + index) { if (adding) pinFromCatalog(app, true) else launch(app) }
            if (!adding) item.setOnLongClickListener { tileMenu(app); true }
            item.setOnKeyListener { _, key, event ->
                val delta = when {
                    key == KeyEvent.KEYCODE_DPAD_DOWN && index == 2 && state.offset + 3 < found.size -> 1
                    key == KeyEvent.KEYCODE_DPAD_UP && index == 0 && state.offset > 0 -> -1
                    else -> 0
                }
                if (delta == 0 || event.action != KeyEvent.ACTION_DOWN) false
                else {
                    state.offset += delta
                    update(index)
                    true
                }
            }
        }
        if (focus != null) results.getChildAt(focus)?.requestFocus()
    }
    input.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(s: Editable?) {
            state.query = s.toString()
            state.offset = 0
            update()
        }
    })
    fun drawKeys(switching: Boolean) {
        keyboard.removeAllViews()
        val rows = when (state.layout) {
            1 -> listOf("1234567890", ".,:!?+-_", "()/@#")
            2 -> listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")
            else -> listOf("ЙЦУКЕНГШЩЗХЪ", "ФЫВАПРОЛДЖЭ", "ЯЧСМИТЬБЮЁ")
        }
        rows.forEachIndexed { r, row ->
            val start = (1092 - row.length * 91) / 2
            row.forEachIndexed { c, ch ->
                val key = keyboard.putUi(uiText(ch.toString(), 41, centered = true).apply {
                    background = glass(45)
                }, start + c * 91, r * 111, 81, 81)
                focusKey(key, 1010 + r * 12 + c) {
                    val text = if (input.length() == 0) ch.toString() else ch.lowercase()
                    input.append(text)
                }
                key.isFocusedByDefault = r == 2 && c == 4
                if (r == 0) key.nextFocusUpId = input.id
            }
        }
        val mode = keyboard.putUi(uiText(listOf("123", "ABC", "АБВ")[state.layout], 38, centered = true)
            .apply { background = glass() }, 13, 348, 182, 102)
        focusKey(mode, 1060) {
            state.layout = (state.layout + 1) % 3
            drawKeys(true)
        }
        val space = keyboard.putUi(uiText("Пробел", 42, centered = true).apply { background = glass() },
            248, 348, 552, 102)
        focusKey(space, 1061) { input.append(" ") }
        val delete = keyboard.putUi(uiText("⌫", 51, centered = true).apply { background = glass() },
            854, 348, 201, 102)
        delete.contentDescription = "Стереть символ. Удерживайте OK, чтобы очистить"
        focusKey(delete, 1062) {
            if (input.length() > 0) input.text.delete(input.length() - 1, input.length())
        }
        delete.setOnLongClickListener { input.text.clear(); true }
        if (switching) mode.requestFocus()
    }
    drawKeys(false)
    update()
    return page
}
