package io.github.hadiazraq.acronome

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)

/** Keeps the state JSON in a file, replaced atomically on every write. */
class FileStateStorage(private val file: File) : StateStorage {
    override fun read(): String? = runCatching { file.takeIf { it.exists() }?.readText() }.getOrNull()
    override fun write(text: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(text)
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}

@Composable
actual fun rememberClipboard(): PlatformClipboard {
    val context = LocalContext.current
    return remember(context) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        object : PlatformClipboard {
            override fun copy(text: String) = cm.setPrimaryClip(ClipData.newPlainText("Acronome", text))
            override fun paste(): String? =
                cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        }
    }
}
