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

// One teal accent on neutral surfaces, like the iPhone and Mac apps (instead of Material's default lavender).
private val LightScheme = lightColorScheme(
    primary = Teal, onPrimary = Color.White,
    primaryContainer = Color(0xFFCCE8E4), onPrimaryContainer = Color(0xFF00201D),
    secondary = Color(0xFF4A6360), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5E8E5), onSecondaryContainer = Color(0xFF06201D),
    background = Color(0xFFF8FAF9), onBackground = Color(0xFF191C1C),
    surface = Color(0xFFF8FAF9), onSurface = Color(0xFF191C1C),
    surfaceVariant = Color(0xFFDAE5E2), onSurfaceVariant = Color(0xFF3F4947),
    outline = Color(0xFF6F7977), outlineVariant = Color(0xFFBEC9C6),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF2F5F4),
    surfaceContainer = Color(0xFFECF0EF), surfaceContainerHigh = Color(0xFFE6EBEA), surfaceContainerHighest = Color(0xFFE1E8E6),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF4FD8C5), onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF00504A), onPrimaryContainer = Color(0xFF9CF2E6),
    secondary = Color(0xFFB1CCC8), onSecondary = Color(0xFF1C3532),
    secondaryContainer = Color(0xFF324B47), onSecondaryContainer = Color(0xFFCDE8E4),
    background = Color(0xFF0E1514), onBackground = Color(0xFFDEE4E1),
    surface = Color(0xFF0E1514), onSurface = Color(0xFFDEE4E1),
    surfaceVariant = Color(0xFF3F4947), onSurfaceVariant = Color(0xFFBEC9C6),
    outline = Color(0xFF899390), outlineVariant = Color(0xFF3F4947),
    surfaceContainerLowest = Color(0xFF090F0F), surfaceContainerLow = Color(0xFF161D1C),
    surfaceContainer = Color(0xFF1A2120), surfaceContainerHigh = Color(0xFF252B2B), surfaceContainerHighest = Color(0xFF2F3636),
)

@Composable
fun AcronomeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkScheme else LightScheme, content = content)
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
        // Cap the content width so lines stay readable on tablets and in wide desktop windows.
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
          Box(Modifier.widthIn(max = 720.dp).fillMaxHeight()) {
            when (tab) {
                Tab.Lookup -> LookupScreen(library, store, ai)
                Tab.Expand -> ExpandScreen(library, store)
                Tab.Cards -> CardsScreen(library, store)
                Tab.Mine -> MineScreen(store)
                Tab.Settings -> SettingsScreen(library, ai)
            }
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
