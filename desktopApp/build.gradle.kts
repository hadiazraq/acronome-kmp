import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.foundation)
    implementation(compose.ui)
    implementation(libs.jna.platform)
    implementation(libs.kotlinx.serialization.json)
}

compose.desktop {
    application {
        mainClass = "io.github.hadiazraq.acronome.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Dmg)
            packageName = "Acronome"
            packageVersion = rootProject.property("appVersion") as String
            // the running app reads its own version from this property (see DesktopUpdatePlatform)
            jvmArgs("-Dacronome.version=${rootProject.property("appVersion")}")
            description = "Biomedical abbreviation lookup"
            vendor = "Hadi Azraq"
            modules("java.instrument", "jdk.unsupported")   // from suggestRuntimeModules; keeps the installer small
            windows {
                iconFile.set(project.file("icons/Acronome.ico"))
                menuGroup = "Acronome"
                upgradeUuid = "38acdca6-47b1-4a60-a47f-c30d2e627f24"
                shortcut = true
                perUserInstall = true   // installs without administrator rights
                dirChooser = true
            }
            macOS {
                iconFile.set(project.file("icons/Acronome.icns"))
                bundleID = "io.github.hadiazraq.acronome.desktop"
            }
        }
    }
}
