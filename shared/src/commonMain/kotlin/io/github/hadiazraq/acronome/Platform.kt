package io.github.hadiazraq.acronome

import androidx.compose.runtime.Composable

/** Handles the system Back gesture/button (Android). A no-op on desktop. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

interface PlatformClipboard {
    fun copy(text: String)
    fun paste(): String?
}

@Composable
expect fun rememberClipboard(): PlatformClipboard
