package io.github.hadiazraq.acronome.desktop

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberWindowState
import io.github.hadiazraq.acronome.AcronomeTheme
import io.github.hadiazraq.acronome.CardSurface
import io.github.hadiazraq.acronome.ChipRow
import io.github.hadiazraq.acronome.PillButton
import io.github.hadiazraq.acronome.PillStyle
import io.github.hadiazraq.acronome.SectionTitle
import io.github.hadiazraq.acronome.App
import io.github.hadiazraq.acronome.DesktopOptions
import io.github.hadiazraq.acronome.DesktopUpdatePlatform
import io.github.hadiazraq.acronome.FileSecretStore
import io.github.hadiazraq.acronome.FileStateStorage
import io.github.hadiazraq.acronome.FileStorageProvider
import io.github.hadiazraq.acronome.LookupRequest
import io.github.hadiazraq.acronome.PlatformServices
import io.github.hadiazraq.acronome.QuickPanel
import io.github.hadiazraq.acronome.SecretStore
import io.github.hadiazraq.acronome.UrlConnectionHttpClient
import io.github.hadiazraq.acronome.rememberAppState
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File

private fun resourcePainter(name: String): Painter = BitmapPainter(useResource(name) { loadImageBitmap(it) })

/** Opens the quick panel on the screen the mouse is on, upper-middle like Spotlight. */
private fun placeQuickPanel(window: java.awt.Window) {
    val mouse = runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull()
    val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices
        .firstOrNull { mouse != null && it.defaultConfiguration.bounds.contains(mouse) }
        ?.defaultConfiguration?.bounds
        ?: GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration.bounds
    window.setLocation(screen.x + (screen.width - window.width) / 2, screen.y + screen.height / 6)
}

fun main(args: Array<String>) = application {
    val dir = FileStateStorage.defaultFile().parentFile
    val secrets: SecretStore =
        if (isWindows) WindowsDpapiSecretStore(File(dir, "secrets-dpapi.json")) else FileSecretStore(File(dir, "secrets.json"))
    val services = remember { PlatformServices(FileStorageProvider(dir), secrets, UrlConnectionHttpClient(), DesktopUpdatePlatform(::exitApplication)) }
    val state = rememberAppState(services)
    val prefs = remember { DesktopPrefs(FileStateStorage(File(dir, "desktop.json"))) }
    val hotkey = remember { createHotkey() }
    val icon = remember { resourcePainter("icon.png") }
    val trayIcon = remember { resourcePainter("tray.png") }
    val trayOk = remember { isTraySupported }

    var mainVisible by remember { mutableStateOf("--background" !in args) }
    var quickVisible by remember { mutableStateOf("--quick" in args) }
    var quickToken by remember { mutableIntStateOf(0) }
    var hotkeyOk by remember { mutableStateOf<Boolean?>(null) }

    fun toggleQuick() {
        if (!quickVisible) quickToken++
        quickVisible = !quickVisible
    }

    fun showMain(request: LookupRequest?) {
        if (request != null) state.lookupRequest = request
        quickVisible = false
        mainVisible = true
    }

    // System-wide shortcut (Windows). Re-registered whenever the preset changes.
    DisposableEffect(prefs.preset) {
        hotkeyOk = hotkey.register(prefs.preset) { toggleQuick() }
        onDispose { hotkey.unregister() }
    }

    if (trayOk) {
        Tray(
            icon = trayIcon,
            tooltip = "Acronome",
            onAction = { toggleQuick() },
            menu = {
                Item("Quick lookup  (${prefs.preset.label})", onClick = { toggleQuick() })
                Item("Open Acronome", onClick = { showMain(null) })
                Separator()
                Item("Quit", onClick = ::exitApplication)
            },
        )
    }

    // Main window: closing it hides it to the tray (the app keeps listening for the shortcut).
    Window(
        onCloseRequest = { if (trayOk) mainVisible = false else exitApplication() },
        visible = mainVisible,
        title = "Acronome",
        icon = icon,
        state = rememberWindowState(size = DpSize(1000.dp, 720.dp)),
    ) {
        LaunchedEffect(Unit) { window.minimumSize = Dimension(420, 560) }
        LaunchedEffect(mainVisible) {
            if (mainVisible) { window.toFront(); window.requestFocus() }
        }
        MenuBar {
            Menu("Acronome") {
                Item("Quick lookup", shortcut = KeyShortcut(Key.Spacebar, ctrl = true, alt = true), onClick = { toggleQuick() })
                Separator()
                if (trayOk) Item("Hide window", onClick = { mainVisible = false })
                Item("Quit", onClick = ::exitApplication)
            }
        }
        App(
            state,
            DesktopOptions(
                autoFocusSearch = true,
                extraSettings = { ShortcutSettings(prefs, hotkeyOk, trayOk) },
            ),
        )
    }

    // Quick panel: small borderless window that hides when it loses focus, like the Mac panel.
    Window(
        onCloseRequest = { quickVisible = false },
        visible = quickVisible,
        title = "Acronome quick lookup",
        icon = icon,
        undecorated = true,
        alwaysOnTop = true,
        resizable = true,
        state = rememberWindowState(size = DpSize(880.dp, 520.dp)),
    ) {
        var hadFocus by remember { mutableStateOf(false) }
        DisposableEffect(window) {
            val l = object : WindowAdapter() {
                override fun windowGainedFocus(e: WindowEvent?) { hadFocus = true }
                override fun windowLostFocus(e: WindowEvent?) { if (hadFocus) { hadFocus = false; quickVisible = false } }
            }
            window.addWindowFocusListener(l)
            onDispose { window.removeWindowFocusListener(l) }
        }
        LaunchedEffect(quickVisible, quickToken) {
            if (quickVisible) {
                hadFocus = false
                placeQuickPanel(window)
                window.toFront()
                window.requestFocus()
                forceForeground(window)
            }
        }
        AcronomeTheme {
            Surface(Modifier.fillMaxSize().border(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                QuickPanel(
                    state, quickToken,
                    onClose = { quickVisible = false },
                    onOpenMain = { showMain(it) },
                )
            }
        }
    }
}

/** Shown in Settings on desktop: choose the global shortcut. */
@Composable
private fun ShortcutSettings(prefs: DesktopPrefs, active: Boolean?, trayOk: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Quick lookup shortcut")
        CardSurface {
            ChipRow {
                for (p in HotkeyPreset.all) {
                    PillButton(
                        p.label, { prefs.usePreset(p) }, height = 36.dp,
                        style = if (prefs.preset.id == p.id) PillStyle.Filled else PillStyle.Tonal,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            val note = when {
                !isWindows -> "System-wide shortcuts are available on Windows. Here, use the tray icon or Ctrl+Alt+Space while Acronome is focused."
                active == true -> "Active: press ${prefs.preset.label} anywhere to open the quick lookup panel."
                active == false -> "Windows wouldn’t register ${prefs.preset.label}: another app may already use it. Choose a different shortcut."
                else -> "Registering the shortcut…"
            }
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (trayOk) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Closing the window keeps Acronome running in the tray so the shortcut keeps working. Quit from the tray icon.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
