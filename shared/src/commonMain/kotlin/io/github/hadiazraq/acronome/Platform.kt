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

/** Lets the user pick where to save a text file, or choose a text file to open. */
interface FilePicker {
    /** Asks where to save [text]; [onDone] gets true if it was written, false if cancelled or failed. */
    fun saveText(suggestedName: String, text: String, onDone: (Boolean) -> Unit)

    /** Asks for a file to open; [onText] gets its text, or null if cancelled or unreadable. */
    fun openText(onText: (String?) -> Unit)
}

@Composable
expect fun rememberFilePicker(): FilePicker
