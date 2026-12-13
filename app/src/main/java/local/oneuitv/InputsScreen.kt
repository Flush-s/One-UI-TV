package local.oneuitv

import android.app.AlertDialog
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.text.InputFilter
import android.view.KeyEvent
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import java.util.WeakHashMap

private val lastInput = WeakHashMap<MainActivity, String>()

fun MainActivity.inputsScreen(): View {
    val page = uiPage("Источники")
    val manager = getSystemService(TvInputManager::class.java)
    val ports = runCatching {
        manager?.tvInputList.orEmpty().filter { it.type == TvInputInfo.TYPE_HDMI && it.isPassthroughInput }
            .sortedBy { it.id }
    }.getOrDefault(emptyList())
    if (ports.isEmpty()) {
        val note = page.putUi(uiBox().apply { background = glass(69) }, 179, 351, 1562, 385)
        note.putUi(uiIcon("hdmi", 119), 721, 40, 119, 119)
        note.putUi(uiText("Выберите HDMI кнопкой источников на пульте ТВ", 47, centered = true),
            47, 166, 1468, 92)
        val exit = note.putUi(uiText("Назад", 40, centered = true).apply { background = glass() },
            600, 263, 362, 87)
        uiButton(exit, 9599) { back() }
        exit.isFocusedByDefault = true
        return page
    }
    fun portTitle(port: TvInputInfo): String {
        val source = runCatching { port.loadLabel(this)?.toString() }.getOrNull()
        return source?.takeIf { it.isNotBlank() } ?: "HDMI ${ports.indexOf(port) + 1}"
    }
    fun alias(port: TvInputInfo): String? =
        prefs.getString("inputAlias." + port.id, null) ?: runCatching {
            port.loadCustomLabel(this)?.toString()?.takeIf { it.isNotBlank() }
        }.getOrNull()

    var selected = ports.indexOfFirst { it.id == lastInput[this] }.coerceAtLeast(0)
    val cards = page.putUi(uiBox(), 61, 321, 1798, 546)
    val rename = page.putUi(uiBox().apply { background = glass(56) }, 737, 924, 447, 97)
    rename.putUi(uiIcon("edit", 46), 54, 25, 46, 46)
    rename.putUi(uiText("Переименовать", 36), 121, 0, 316, 97)
    uiButton(rename, 9598) {
        val port = ports[selected]
        val entry = EditText(this).apply {
            filters = arrayOf(InputFilter.LengthFilter(38))
            setSingleLine()
            hint = "Название в лаунчере"
            setText(alias(port).orEmpty())
            selectAll()
        }
        AlertDialog.Builder(this).setTitle(portTitle(port)).setView(entry)
            .setPositiveButton("Сохранить") { _, _ ->
                prefs.edit().putString("inputAlias." + port.id, entry.text.toString().trim().ifBlank { null }).apply()
                refresh()
            }
            .setNegativeButton("Отмена", null).show()
    }

    fun render(focus: Boolean) {
        cards.removeAllViews()
        val first = selected / 3 * 3
        val visible = ports.drop(first).take(3)
        visible.forEachIndexed { index, port ->
            val position = first + index
            val state = runCatching { manager?.getInputState(port.id) }.getOrNull()
            val title = portTitle(port)
            val label = alias(port)
            val detail = label ?: when (state) {
                TvInputManager.INPUT_STATE_CONNECTED -> "Подключено"
                TvInputManager.INPUT_STATE_CONNECTED_STANDBY -> "Режим ожидания"
                TvInputManager.INPUT_STATE_DISCONNECTED -> "Нет сигнала"
                else -> "HDMI"
            }
            val image = when {
                detail.contains("игр", true) || detail.contains("консол", true) || detail.contains("game", true) -> R.drawable.gamepad
                detail.contains("компьют", true) || detail.contains("ноутбук", true) || detail.equals("ПК", true) || detail.equals("PC", true) -> R.drawable.laptop
                else -> R.drawable.hdmi
            }
            val card = cards.putUi(uiBox().apply { background = glass(80) },
                (3 - visible.size) * 300 + 601 * index, 0, 589, 536)
            card.putUi(ImageView(this).apply {
                setImageResource(image)
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = glass(42)
                clipToOutline = true
            }, 53, 38, 483, 288)
            card.putUi(uiText(title, 60, centered = true), 24, 343, 541, 89)
            card.putUi(uiText(detail, 39, centered = true).apply { alpha = .86f }, 20, 425, 549, 64)
            if (state == TvInputManager.INPUT_STATE_CONNECTED) {
                card.putUi(View(this).apply { background = glass(14, accent(), accent(), 0) }, 64, 375, 25, 25)
            }
            card.contentDescription = "$title. $detail"
            uiButton(card, 9500 + position) {
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(port.id)))
                }.onFailure { message("Для этого входа используйте кнопку источников на пульте ТВ") }
            }
            card.isFocusedByDefault = position == selected
            card.nextFocusDownId = rename.id
            card.whenFocused {
                selected = position
                lastInput[this] = port.id
                rename.nextFocusUpId = card.id
            }
            card.setOnKeyListener { _, key, event ->
                val delta = when {
                    key == KeyEvent.KEYCODE_DPAD_RIGHT && index == 2 -> 1
                    key == KeyEvent.KEYCODE_DPAD_LEFT && index == 0 -> -1
                    else -> 0
                }
                if (event.action == KeyEvent.ACTION_DOWN && delta != 0 && position + delta in ports.indices) {
                    selected = position + delta
                    render(true)
                    true
                } else false
            }
        }
        rename.nextFocusUpId = 9500 + selected
        if (focus) cards.getChildAt(selected - first).requestFocus()
    }
    render(false)
    return page
}
