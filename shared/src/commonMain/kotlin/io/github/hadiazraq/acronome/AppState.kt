package io.github.hadiazraq.acronome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.hadiazraq.acronome.resources.Res
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Asks the main window to open the Lookup tab with this query (used by the quick-lookup panel). */
class LookupRequest(val query: String, val term: Boolean = false, val entry: Entry? = null)

/** Things only the desktop app adds to the shared UI. */
class DesktopOptions(
    val autoFocusSearch: Boolean = false,
    val extraSettings: (@Composable () -> Unit)? = null,
)

/** Where the optional MEDLINE download stands. */
sealed interface MedlineStatus {
    data object Idle : MedlineStatus
    /** [fraction] is null while the size is unknown. */
    data class Downloading(val fraction: Float?) : MedlineStatus
    data object Converting : MedlineStatus
    data class Failed(val message: String) : MedlineStatus
}

/** Everything the app shares between its windows: the library, My Entries, AI and settings. */
class AppState(val services: PlatformServices) {
    val store = UserStore(services.storage.file("state.json"))
    val ai: AiKit = run {
        val settings = AiSettings(services.storage.file("settings.json"))
        val notes = AiNotes(services.storage.file("ai-notes.json"))
        AiKit(settings, notes, services.secrets, AiService(settings, services.secrets, services.http, notes))
    }

    val updateSettings = UpdateSettings(services.storage.file("updates.json"))
    var updateStatus by mutableStateOf<UpdateStatus>(UpdateStatus.Idle); private set
    private var updateJob: kotlinx.coroutines.Job? = null

    /** Looks for a newer release on GitHub. [manual] checks report "up to date" and errors; the automatic check on launch stays quiet. */
    fun checkForUpdates(manual: Boolean) {
        val platform = services.updater
        val asset = platform.assetName ?: return
        if (updateStatus is UpdateStatus.Checking || updateStatus is UpdateStatus.Downloading) return
        if (!manual && !updateSettings.auto) return
        updateStatus = UpdateStatus.Checking
        updateJob = appScope.launch {
            updateStatus = try {
                Updates.check(services.http, platform.currentVersion, asset)?.let { UpdateStatus.Available(it) }
                    ?: if (manual) UpdateStatus.UpToDate else UpdateStatus.Idle
            } catch (e: kotlin.coroutines.cancellation.CancellationException) { throw e }
            catch (t: Throwable) { if (manual) UpdateStatus.Failed(t.message ?: "The update check failed.") else UpdateStatus.Idle }
        }
    }

    /** Downloads the update, verifies its checksum and hands it to the system installer. */
    fun installUpdate() {
        val info = (updateStatus as? UpdateStatus.Available)?.info ?: return
        updateStatus = UpdateStatus.Downloading(info, 0f)
        updateJob = appScope.launch {
            updateStatus = try {
                val bytes = Updates.download(services.http, info) { updateStatus = UpdateStatus.Downloading(info, it) }
                val problem = services.updater.install(bytes, info.assetName)
                if (problem == null) UpdateStatus.Handoff("The installer for ${info.version} was opened.") else UpdateStatus.Available(info, problem)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) { throw e }
            catch (t: Throwable) { UpdateStatus.Available(info, t.message ?: "The update failed.") }
        }
    }

    fun dismissUpdateMessage() { if (updateStatus is UpdateStatus.Failed || updateStatus is UpdateStatus.UpToDate || updateStatus is UpdateStatus.Handoff) updateStatus = UpdateStatus.Idle }

    var library by mutableStateOf<Library?>(null); private set
    var loadError by mutableStateOf<String?>(null); private set
    var lookupRequest by mutableStateOf<LookupRequest?>(null)

    private val medlineFile = services.storage.file("medline.json")
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var coreJson = ""
    private var hgncJson = ""

    /** True when this build ships the MEDLINE layer itself (developer builds); the download is then not offered. */
    var medlineBundled by mutableStateOf(false); private set
    /** True when the layer was downloaded into this device's app storage. */
    var medlineInstalled by mutableStateOf(false); private set
    var medlineStatus by mutableStateOf<MedlineStatus>(MedlineStatus.Idle); private set

    suspend fun load() {
        if (library != null) return
        try {
            suspend fun read(name: String) = Res.readBytes("files/$name.json").decodeToString()
            // The MEDLINE layer (adam.json) is GPL data that is not shipped in "Lite" builds: it is either absent
            // or downloaded by the user (medline.json in app storage).
            val bundled = try { read("adam") } catch (t: Throwable) { null }
            coreJson = read("core")
            hgncJson = read("hgnc")
            medlineBundled = bundled != null
            val installed = if (bundled == null) medlineFile.read()?.takeIf { it.length > 2 } else null
            library = withContext(Dispatchers.Default) {
                if (installed != null) {
                    try { Library.build(coreJson, installed, hgncJson).also { medlineInstalled = true } }
                    catch (t: Throwable) { Library.build(coreJson, "[]", hgncJson) } // damaged download: behave as not installed
                } else Library.build(coreJson, bundled ?: "[]", hgncJson)
            }
        } catch (t: Throwable) {
            loadError = t.message ?: t.toString()
        }
    }

    /** Downloads, verifies and installs the MEDLINE layer, then rebuilds the library. Runs in the app's own scope, so leaving Settings doesn't cancel it. */
    fun installMedline() {
        if (medlineBundled || medlineStatus is MedlineStatus.Downloading || medlineStatus is MedlineStatus.Converting) return
        medlineStatus = MedlineStatus.Downloading(0f)
        appScope.launch {
            try {
                val json = Medline.fetch(
                    services.http,
                    onProgress = { medlineStatus = MedlineStatus.Downloading(it) },
                    onConverting = { medlineStatus = MedlineStatus.Converting },
                )
                medlineFile.write(json)
                library = Library.build(coreJson, json, hgncJson)
                medlineInstalled = true
                medlineStatus = MedlineStatus.Idle
            } catch (t: Throwable) {
                medlineStatus = MedlineStatus.Failed(t.message ?: "The download failed.")
            }
        }
    }

    /** Deletes the downloaded layer and rebuilds the library without it. */
    fun removeMedline() {
        if (!medlineInstalled) return
        appScope.launch {
            medlineFile.write("[]")
            library = Library.build(coreJson, "[]", hgncJson)
            medlineInstalled = false
            medlineStatus = MedlineStatus.Idle
        }
    }

    fun dismissMedlineError() { if (medlineStatus is MedlineStatus.Failed) medlineStatus = MedlineStatus.Idle }
}

@Composable
fun rememberAppState(services: PlatformServices): AppState {
    val state = remember(services) { AppState(services) }
    LaunchedEffect(state) { state.load(); state.checkForUpdates(manual = false) }
    // Keep the library's "mine" layer in step with the store, whichever window is open.
    LaunchedEffect(state.library, state.store.mine) { state.library?.setMine(state.store.mine) }
    return state
}
