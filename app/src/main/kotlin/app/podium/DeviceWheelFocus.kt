package app.podium

import androidx.compose.runtime.saveable.listSaver
import kotlin.math.abs

/** The shell's focus follows a device identity through changes to the Bluetooth list. */
internal class DeviceWheelFocus(private var current: Entry? = null) {
    data class Entry(val key: String, val section: String, val index: Int)

    fun sync(entries: List<Entry>): Int? {
        val previous = current
        current = previous?.let { old ->
            entries.firstOrNull { it.key == old.key }
                ?: entries.filter { it.section == old.section }.minByOrNull { abs(it.index - old.index) }
                ?: entries.firstOrNull { it.key == "bluetooth" || it.key == "system-output" }
        } ?: entries.firstOrNull()
        return current?.index
    }

    fun move(entries: List<Entry>, detents: Int): Int? {
        val index = sync(entries) ?: return null
        val position = entries.indexOfFirst { it.index == index }
        current = entries[(position.toLong() + detents).coerceIn(0L, entries.lastIndex.toLong()).toInt()]
        return current?.index
    }

    companion object {
        val Saver = listSaver<DeviceWheelFocus, Any>(
            save = { focus -> focus.current?.let { listOf(it.key, it.section, it.index) }.orEmpty() },
            restore = { rows -> DeviceWheelFocus(if (rows.isEmpty()) null else Entry(rows[0] as String, rows[1] as String, rows[2] as Int)) },
        )
    }

    fun select(entries: List<Entry>, index: Int) {
        entries.firstOrNull { it.index == index }?.let { current = it }
    }
}
