package io.github.hadiazraq.acronome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {}

/** Keeps the state JSON in a file, replaced atomically on every write. */
class FileStateStorage(private val file: File) : StateStorage {
    override fun read(): String? = runCatching { file.takeIf { it.exists() }?.readText() }.getOrNull()
    override fun write(text: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(text)
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    companion object {
        /** Windows: %APPDATA%\Acronome, macOS: ~/Library/Application Support/Acronome, else ~/.acronome. */
        fun defaultFile(): File {
            val os = System.getProperty("os.name").lowercase()
            val home = System.getProperty("user.home")
            val dir = when {
                "win" in os -> File(System.getenv("APPDATA") ?: "$home/AppData/Roaming", "Acronome")
                "mac" in os -> File(home, "Library/Application Support/Acronome")
                else -> File(home, ".acronome")
            }
            return File(dir, "state.json")
        }
    }
}

@Composable
actual fun rememberClipboard(): PlatformClipboard = remember {
    object : PlatformClipboard {
        private val cb get() = Toolkit.getDefaultToolkit().systemClipboard
        override fun copy(text: String) = cb.setContents(StringSelection(text), null)
        override fun paste(): String? = runCatching { cb.getData(DataFlavor.stringFlavor) as? String }.getOrNull()
    }
}
