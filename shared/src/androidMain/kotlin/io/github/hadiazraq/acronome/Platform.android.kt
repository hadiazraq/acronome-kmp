package io.github.hadiazraq.acronome

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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

@Composable
actual fun rememberFilePicker(): FilePicker {
    val context = LocalContext.current
    val pending = remember { Pending() }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val text = pending.saveText
        val done = pending.onSaved
        pending.saveText = null; pending.onSaved = null
        if (uri == null || text == null) done?.invoke(false)
        else done?.invoke(
            runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.encodeToByteArray()) } }.isSuccess,
        )
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val cb = pending.onOpened
        pending.onOpened = null
        cb?.invoke(
            uri?.let { runCatching { context.contentResolver.openInputStream(it)!!.bufferedReader().use { r -> r.readText() } }.getOrNull() },
        )
    }
    return remember {
        object : FilePicker {
            override fun saveText(suggestedName: String, text: String, onDone: (Boolean) -> Unit) {
                pending.saveText = text; pending.onSaved = onDone
                saveLauncher.launch(suggestedName)
            }
            override fun openText(onText: (String?) -> Unit) {
                pending.onOpened = onText
                openLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
            }
        }
    }
}

private class Pending {
    var saveText: String? = null
    var onSaved: ((Boolean) -> Unit)? = null
    var onOpened: ((String?) -> Unit)? = null
}
