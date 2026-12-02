import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import io.github.hadiazraq.acronome.App
import io.github.hadiazraq.acronome.FileSecretStore
import io.github.hadiazraq.acronome.FileStateStorage
import io.github.hadiazraq.acronome.FileStorageProvider
import io.github.hadiazraq.acronome.PlatformServices
import io.github.hadiazraq.acronome.UrlConnectionHttpClient
import java.io.File

fun main() = application {
    val dir = FileStateStorage.defaultFile().parentFile
    val services = PlatformServices(FileStorageProvider(dir), FileSecretStore(File(dir, "secrets.json")), UrlConnectionHttpClient())
    Window(onCloseRequest = ::exitApplication, title = "Acronome") { App(services) }
}
