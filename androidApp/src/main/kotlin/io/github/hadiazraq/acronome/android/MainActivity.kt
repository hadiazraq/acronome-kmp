package io.github.hadiazraq.acronome.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.github.hadiazraq.acronome.AndroidUpdatePlatform
import io.github.hadiazraq.acronome.App
import io.github.hadiazraq.acronome.FileStorageProvider
import io.github.hadiazraq.acronome.KeystoreSecretStore
import io.github.hadiazraq.acronome.PlatformServices
import io.github.hadiazraq.acronome.UrlConnectionHttpClient

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val services = PlatformServices(FileStorageProvider(filesDir), KeystoreSecretStore(this), UrlConnectionHttpClient(), AndroidUpdatePlatform(this))
        setContent { App(services) }
    }
}
