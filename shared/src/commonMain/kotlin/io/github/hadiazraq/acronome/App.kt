package io.github.hadiazraq.acronome

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun App(services: PlatformServices) = App(rememberAppState(services))

@Composable
fun App(state: AppState, desktop: DesktopOptions = DesktopOptions()) {
    AcronomeTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                val lib = state.library
                when {
                    state.loadError != null -> Text("Could not load the library: ${state.loadError}", Modifier.padding(24.dp))
                    lib == null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(strokeWidth = 3.dp)
                        Spacer(Modifier.height(14.dp))
                        Text("Loading library…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    else -> CompositionLocalProvider(LocalLibrary provides lib) { MainTabs(lib, state, desktop) }
                }
            }
        }
    }
}

private enum class Tab(val label: String, val icon: ImageVector, val maxWidth: Dp) {
    Lookup("Lookup", AppIcons.Search, 780.dp),
    Expand("Expand", AppIcons.Expand, 1180.dp),
    Cards("Cards", AppIcons.Cards, 560.dp),
    Mine("Mine", AppIcons.Bookmark, 760.dp),
    Settings("Settings", AppIcons.Settings, 680.dp),
}

@Composable
private fun MainTabs(library: Library, state: AppState, desktop: DesktopOptions) {
    var tab by remember { mutableStateOf(Tab.Lookup) }
    // A request from the quick-lookup panel brings the Lookup tab to the front.
    LaunchedEffect(state.lookupRequest) { if (state.lookupRequest != null) tab = Tab.Lookup }

    @Composable
    fun Screen() {
        // Cap the content width so lines stay readable on tablets and in wide desktop windows.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = tab.maxWidth).fillMaxHeight()) {
                when (tab) {
                    Tab.Lookup -> LookupScreen(
                        library, state.store, state.ai, autoFocus = desktop.autoFocusSearch,
                        request = state.lookupRequest, onRequestHandled = { state.lookupRequest = null },
                    )
                    Tab.Expand -> ExpandScreen(library, state.store)
                    Tab.Cards -> CardsScreen(library, state.store)
                    Tab.Mine -> MineScreen(state.store)
                    Tab.Settings -> SettingsScreen(library, state, desktop.extraSettings)
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
    UpdateBanner(state)
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        if (maxWidth >= 840.dp) {
            // Wide windows (desktop, tablets): navigation rail on the left.
            Row(Modifier.fillMaxSize()) {
                Rail(tab) { tab = it }
                Box(Modifier.weight(1f)) { Screen() }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) { Screen() }
                FloatingTabBar(tab) { tab = it }
            }
        }
    }
    }
}

/** Phone navigation: a floating pill with line icons, like the iPhone tab bar. */
@Composable
private fun FloatingTabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.18f))
                .clip(CircleShape).background(cs.card).border(1.dp, cs.hairline, CircleShape).padding(5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            for (t in Tab.entries) {
                val on = t == selected
                val tint = if (on) cs.primary else cs.onSurface.copy(alpha = 0.78f)
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(if (on) cs.secondaryContainer else Color.Transparent)
                        .clickable { onSelect(t) }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    AppIcon(t.icon, tint, 22.dp)
                    Text(t.label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Rail(selected: Tab, onSelect: (Tab) -> Unit) {
    val cs = MaterialTheme.colorScheme
    NavigationRail(containerColor = cs.surfaceContainerLow, modifier = Modifier.border(1.dp, cs.hairline)) {
        Spacer(Modifier.height(14.dp))
        for (t in Tab.entries) {
            NavigationRailItem(
                selected = selected == t, onClick = { onSelect(t) },
                icon = { AppIcon(t.icon, if (selected == t) cs.primary else cs.onSurfaceVariant, 24.dp) },
                label = { Text(t.label, style = MaterialTheme.typography.labelSmall) },
                colors = NavigationRailItemDefaults.colors(
                    selectedTextColor = cs.primary, unselectedTextColor = cs.onSurfaceVariant, indicatorColor = cs.accentTint,
                ),
            )
        }
    }
}

/** A thin bar that offers a newer version found by the automatic check; the details are in Settings → Updates. */
@Composable
private fun UpdateBanner(state: AppState) {
    var hidden by remember { mutableStateOf<String?>(null) }
    val st = state.updateStatus
    val info = when (st) { is UpdateStatus.Available -> st.info; is UpdateStatus.Downloading -> st.info; else -> null } ?: return
    if (hidden == info.version) return
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(cs.secondaryContainer).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            if (st is UpdateStatus.Downloading) "Downloading version ${info.version}…" else (st as UpdateStatus.Available).note ?: "Version ${info.version} is available.",
            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = cs.onSecondaryContainer,
        )
        if (st is UpdateStatus.Available) {
            PillButton("Install", { state.installUpdate() }, style = PillStyle.Filled)
            LinkText("Later") { hidden = info.version }
        } else CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
    }
}
