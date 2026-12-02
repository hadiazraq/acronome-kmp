# Acronome-KMP

<p>
  <img src="docs/android-lookup.png" width="240" alt="Lookup"> <img src="docs/android-detail.png" width="240" alt="Result card"> <img src="docs/android-dark.png" width="240" alt="Dark mode">
</p>

Kotlin Multiplatform port of [Acronome](../Acronome): one shared module, an Android app and a desktop app (the Windows version).

**Status:** the Android app and the shared logic work and are tested.

- **Lookup** (verified against the Swift app by 6 golden tests): abbreviation and term search, field filter, suggestions, detail page with PubMed/MeSH/HGNC/NCBI links.
- **My Entries** and **Cards** (Leitner flashcards): ported from `UserStore.swift` (9 unit tests). State is saved as `state.json` in the **same format as the Swift apps and the web backup**, so backups are interchangeable (`UserStore.exportData/importData`)
- **Backup export/import** (Mine tab → Backup): saves and loads the same JSON as the Swift apps and the web page, through the system file picker (Android) or a file dialog (desktop). Imports merge: existing entries are kept, new ones are added, cards from the file overwrite local ones (as in the Swift app). Bad files are refused without changing anything. Checked by decoding an Android export with the Swift app's own `Backup` type..
- **Expand** (`Expander.swift`): finds abbreviations in pasted text, detects "long form (SF)" definitions (Schwartz & Hearst), handles plurals and hyphenated forms, picks the likeliest meaning from the surrounding text, and copies a glossary or an APA first-use version. Verified token-for-token against the Swift app on 7 sample texts (`ExpanderGoldenTest`). Copy and Paste work through `PlatformClipboard`.
- **Settings + AI assistant** (`ClaudeCore.swift`): Explain (a saved, regeneratable note per meaning) and Ask (proposes meanings for abbreviations not in the database, with "Save to My Entries") using **Claude (Anthropic API)** or **Gemini (Google AI Studio)**. Same prompts and error handling as the Swift app (Gemini "thinking token" headroom, blocked/empty/MAX_TOKENS messages, custom model ID). 19 unit tests run against a fake HTTP server and check the exact requests sent to each provider. API keys are encrypted with the Android Keystore (desktop: a private file in the user folder, TODO: Credential Manager / Keychain). Verified on the emulator against the real Google endpoint with a fake key.
- Tabs, system Back handling, state kept across rotation. Checked on the Android emulator, including a full app restart.

`./gradlew :shared:desktopTest` runs all 41 tests on the Mac.

**Not yet ported:** the Claude Code CLI provider (macOS only). **The Windows shell is built but has not been run on Windows yet** (see below).

Build notes: `compileSdk` is 37 because the current Compose libraries require it (install `platforms;android-37.0`).

## Layout

| Module | What it is |
|---|---|
| `shared` | Compose UI + (soon) lookup logic. Targets: Android library and desktop JVM. Holds the 5 MB JSON data in `src/commonMain/composeResources/files/` (copied from `Acronome/Resources/data`). |
| `androidApp` | Thin Android app, `MainActivity` calls `App()`. |
| `desktopApp` | Thin Compose Desktop app. Packages to `.msi`/`.exe`/`.dmg`. |

Pinned: Kotlin 2.4.21, Compose Multiplatform 1.12.2, AGP 9.5.3, Gradle 9.x, JDK 17+.

## First commands (JAVA_HOME = Homebrew openjdk@17)

```bash
export JAVA_HOME=$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home
./gradlew :shared:desktopTest          # tests on the Mac, no emulator
./gradlew :desktopApp:run              # desktop UI as a Mac window
./gradlew :androidApp:installDebug     # needs the Pixel_Acronome emulator running or a USB phone
```

If the first sync fails, the likeliest cause is a plugin-version mismatch (AGP 9 uses the new `com.android.kotlin.multiplatform.library` plugin). Fix versions in `gradle/libs.versions.toml`.

## Roadmap

1. ~~**Port the logic**~~ (done, see status) from `Acronome/Sources/Acronome/Library.swift` (~420 lines) into `shared/commonMain`:
   - `norm`, `lfnorm`, `senseKey` (Greek letters, alpha/beta words, ASCII-alnum only). There is no `Normalizer` in common Kotlin: use `expect/actual` (`java.text.Normalizer` NFKD, strip `\p{Mn}`) with an actual in both `androidMain` and `desktopMain`.
   - Build indexes from `core.json`, `adam.json`, `hgnc.json` (arrays of mixed-type rows: parse with `kotlinx.serialization` `JsonArray`). Merge MEDLINE rows into core entries by `senseKey`.
   - `search`, `prefixMatches`, `fuzzy` (one-edit), `reverse` (English/German), `share`.
   - Load via `Res.readBytes("files/core.json")`.
2. **Golden tests:** compile `Library.swift` + `UserStore.swift` with a tiny Swift `main`, dump results for ~50 queries (search top 10, prefix, fuzzy, reverse totals) to `shared/src/desktopTest/resources/golden.json`, and assert the Kotlin output matches. Known risk: `localizedCaseInsensitiveCompare` tie-breaks.
3. **UI:** lookup screen first (mirrors `iOS/Sources/LookupViews.swift`), then the other views, `UserStore` (my entries) and the Claude client (`ClaudeCore.swift`, API key in Android Keystore).
4. **Windows desktop shell:** global hotkey + tray + quick-lookup window (spike this first; JNativeHook or JNA). Test in a Windows 11 ARM VM or GitHub Actions `windows-latest`.

## Environment on this Mac

Android SDK at `~/Library/Android/sdk` (API 35, emulator, arm64 image), AVD `Pixel_Acronome`, Android Studio in `/Applications`.

## Release APK

```bash
export JAVA_HOME=$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home
./gradlew :androidApp:assembleRelease   # -> androidApp/build/outputs/apk/release/androidApp-release.apk
```

Signed with `signing/acronome-release.jks` using `keystore.properties` (both git-ignored; **back them up**: an app can only be updated by an APK signed with the same key). Not minified. Bump `versionCode`/`versionName` in `androidApp/build.gradle.kts` for each release.

## Data and licences

`core.json` (hand-checked list) and `hgnc.json` (HGNC symbols, CC0) are in the repo. **`adam.json` (MEDLINE abbreviations, from ADAM, GPL) is not committed**, the same rule as the main Acronome project. After cloning, build it there (`python3 scripts/fetch_data.py`) and run `scripts/sync-data.sh`. Without it the app still works but has about 28,000 entries. **An APK built with `adam.json` contains that GPL data**, so the GPL's terms apply if you distribute it (see `THIRD_PARTY_NOTICES.md` in the main project).

## Look and feel

The Android and desktop apps follow the visual language of the Mac and iPhone apps (`Theme.swift`): one teal accent, white cards on a soft grey page with a hairline edge, large bold titles, a pill search bar and segmented control, teal field chips, a source badge, the "DE" German row, the share bar, and line icons (Feather, MIT) for everything. Phones get compact grouped rows and a floating tab bar; wide windows get Mac-style result cards with inline actions, a navigation rail, a two-pane Expand view with colour-highlighted text, and a Mac-style quick panel. Shared pieces live in `Theme.kt`, `Components.kt` and `Icons.kt`.

## Desktop / Windows app

`desktopApp` is the same shared UI in a desktop shell. Run it on any OS with `./gradlew :desktopApp:run` (add `--args="--quick"` to open the quick panel at start, `--args="--background"` to start in the tray).

- **Quick lookup panel** (port of `QuickPanel.swift`): borderless Spotlight-style window. Type to search, ↑/↓ to choose, **Enter** copies "ABBR — meaning" and closes, **Ctrl+Enter** shows it in the main window, **Ctrl+E** asks the AI assistant, **Esc** or clicking away closes it.
- **Global shortcut** (Windows): `RegisterHotKey` through JNA on its own message-loop thread, default **Ctrl+Alt+Space**, five presets in Settings. It needs no special permission and sees no other keystrokes. On macOS/Linux use the tray icon or the menu shortcut instead.
- **Tray icon**: click for the quick panel; menu for Open / Quit. Closing the main window hides it to the tray so the shortcut keeps working.
- **Layout**: windows wider than 840 dp get a navigation rail instead of the bottom bar.
- **API keys on Windows** are protected with DPAPI (only your Windows account can decrypt them). Elsewhere they are in a private file.
- **Installer**: `./gradlew :desktopApp:packageMsi` (Windows only; needs WiX, which GitHub's `windows-latest` runner has). `.github/workflows/windows.yml` builds it and uploads the `.msi`. Per-user install, no admin rights. The CI build has **no MEDLINE data** (see below).
- On a Mac with Homebrew's JDK, add `-Pcompose.desktop.packaging.checkJdkVendor=false` to package locally; CI uses Temurin and doesn't need it.

**Verified on a Mac only:** the windows, quick panel, keyboard handling, clipboard, tray and packaged `.app`. **Not verified on Windows:** the global hotkey, DPAPI key storage, foreground-focus handling and the `.msi`. Test those first on a real Windows machine.
