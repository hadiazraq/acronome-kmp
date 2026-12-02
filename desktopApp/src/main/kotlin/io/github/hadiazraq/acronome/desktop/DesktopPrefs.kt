package io.github.hadiazraq.acronome.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.hadiazraq.acronome.StateStorage
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class PrefsData(val hotkey: Int = 0)

/** Desktop-only preferences (desktop.json). */
class DesktopPrefs(private val storage: StateStorage) {
    var preset by mutableStateOf(HotkeyPreset.all[0]); private set

    init {
        storage.read()?.let { text ->
            runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<PrefsData>(text) }.getOrNull()
                ?.let { preset = HotkeyPreset.byId(it.hotkey) }
        }
    }

    fun usePreset(p: HotkeyPreset) {
        preset = p
        storage.write(Json.encodeToString(PrefsData(p.id)))
    }
}
