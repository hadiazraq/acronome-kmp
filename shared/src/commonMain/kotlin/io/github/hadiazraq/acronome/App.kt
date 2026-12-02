package io.github.hadiazraq.acronome

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.hadiazraq.acronome.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Teal = Color(0xFF0F766E)

@Composable
fun AcronomeTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFF2DD4BF)) else lightColorScheme(primary = Teal)
    MaterialTheme(colorScheme = scheme, content = content)
}

private suspend fun loadLibrary(): Library {
    suspend fun read(name: String) = Res.readBytes("files/$name.json").decodeToString()
    val core = read("core")
    val adam = read("adam")
    val hgnc = read("hgnc")
    return withContext(Dispatchers.Default) { Library.build(core, adam, hgnc) }
}

@Composable
fun App(services: PlatformServices) {
    AcronomeTheme {
        Surface(Modifier.fillMaxSize()) {
            val store = remember(services) { UserStore(services.storage.file("state.json")) }
            val ai = remember(services) {
                val settings = AiSettings(services.storage.file("settings.json"))
                val notes = AiNotes(services.storage.file("ai-notes.json"))
                AiKit(settings, notes, services.secrets, AiService(settings, services.secrets, services.http, notes))
            }
            var library by remember { mutableStateOf<Library?>(null) }
            var error by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(Unit) {
                try { library = loadLibrary() } catch (t: Throwable) { error = t.message ?: t.toString() }
            }
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                val lib = library
                when {
                    error != null -> Text("Could not load the library: $error", Modifier.padding(24.dp))
                    lib == null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Loading library…")
                    }
                    else -> MainTabs(lib, store, ai)
                }
            }
        }
    }
}

private enum class Tab(val label: String, val glyph: String) {
    Lookup("Lookup", "⌕"), Expand("Expand", "↔"), Cards("Cards", "▤"), Mine("Mine", "★"), Settings("Settings", "⚙"),
}

@Composable
private fun MainTabs(library: Library, store: UserStore, ai: AiKit) {
    // Keep the library's "mine" layer in step with the store.
    LaunchedEffect(library, store.mine) { library.setMine(store.mine) }
    var tab by remember { mutableStateOf(Tab.Lookup) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                Tab.Lookup -> LookupScreen(library, store, ai)
                Tab.Expand -> ExpandScreen(library, store)
                Tab.Cards -> CardsScreen(library, store)
                Tab.Mine -> MineScreen(store)
                Tab.Settings -> SettingsScreen(library, ai)
            }
        }
        NavigationBar {
            for (t in Tab.entries) {
                NavigationBarItem(
                    selected = tab == t, onClick = { tab = t },
                    icon = { Text(t.glyph, style = MaterialTheme.typography.titleLarge) },
                    label = { Text(t.label) },
                )
            }
        }
    }
}
