package io.github.hadiazraq.acronome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.hadiazraq.acronome.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Asks the main window to open the Lookup tab with this query (used by the quick-lookup panel). */
class LookupRequest(val query: String, val term: Boolean = false, val entry: Entry? = null)

/** Things only the desktop app adds to the shared UI. */
class DesktopOptions(
    val autoFocusSearch: Boolean = false,
    val extraSettings: (@Composable () -> Unit)? = null,
)

/** Everything the app shares between its windows: the library, My Entries, AI and settings. */
class AppState(val services: PlatformServices) {
    val store = UserStore(services.storage.file("state.json"))
    val ai: AiKit = run {
        val settings = AiSettings(services.storage.file("settings.json"))
        val notes = AiNotes(services.storage.file("ai-notes.json"))
        AiKit(settings, notes, services.secrets, AiService(settings, services.secrets, services.http, notes))
    }

    var library by mutableStateOf<Library?>(null); private set
    var loadError by mutableStateOf<String?>(null); private set
    var lookupRequest by mutableStateOf<LookupRequest?>(null)

    suspend fun load() {
        if (library != null) return
        try {
            suspend fun read(name: String) = Res.readBytes("files/$name.json").decodeToString()
            // The MEDLINE layer (adam.json) is GPL data that is not shipped in "Lite" builds: treat it as empty.
            suspend fun readOptional(name: String) = try { read(name) } catch (t: Throwable) { "[]" }
            val core = read("core")
            val adam = readOptional("adam")
            val hgnc = read("hgnc")
            library = withContext(Dispatchers.Default) { Library.build(core, adam, hgnc) }
        } catch (t: Throwable) {
            loadError = t.message ?: t.toString()
        }
    }
}

@Composable
fun rememberAppState(services: PlatformServices): AppState {
    val state = remember(services) { AppState(services) }
    LaunchedEffect(state) { state.load() }
    // Keep the library's "mine" layer in step with the store, whichever window is open.
    LaunchedEffect(state.library, state.store.mine) { state.library?.setMine(state.store.mine) }
    return state
}
