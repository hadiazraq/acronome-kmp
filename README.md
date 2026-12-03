<p align="center">
  <img src="docs/icon-512.png" width="128" alt="Acronome icon">
</p>

<h1 align="center">Acronome for Android and Windows</h1>

<p align="center"><b>The abbreviations of the life sciences, one shortcut away.</b><br>
The Android and desktop (Windows) versions of <a href="https://github.com/hadiazraq/acronome">Acronome</a>, the macOS and iPhone app, written once in Kotlin Multiplatform with the same data, the same search logic and the same look.</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-8%2B-3DDC84" alt="Android 8+">
  <img src="https://img.shields.io/badge/Windows-preview-0078D4" alt="Windows (preview)">
  <img src="https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF" alt="Kotlin Multiplatform">
  <img src="https://img.shields.io/badge/license-MIT-blue" alt="MIT License">
</p>

## Screenshots

### Android

<table>
<tr>
<td width="33%" align="center"><img src="docs/android-lookup.png" alt="Android Lookup showing the meanings of PD"></td>
<td width="33%" align="center"><img src="docs/android-detail.png" alt="Android result card for Parkinson's disease"></td>
<td width="33%" align="center"><img src="docs/android-dark.png" alt="Android Lookup in dark mode"></td>
</tr>
<tr>
<td valign="top"><b>Lookup.</b> Every meaning of an abbreviation, ranked by use, with the source of each. Pill search, Abbreviation or Term, and a field filter.</td>
<td valign="top"><b>Result card.</b> Fields, definition, German term, how often the meaning is used in MEDLINE, links, and one-tap AI explanation, copy and flashcard.</td>
<td valign="top"><b>Dark mode.</b> The same teal accent and quiet cards in light and dark.</td>
</tr>
</table>

### Desktop

On a wide window the result cards carry their actions inline and a side rail replaces the tab bar. Expand has two panes with colour-highlighted text, and a quick panel opens from a global shortcut or the tray icon.

<p align="center"><img src="docs/desktop-lookup.png" width="760" alt="Desktop Lookup showing the 28 meanings of PD"></p>

<p align="center"><img src="docs/desktop-expand.png" width="760" alt="Desktop Expand with highlighted abbreviations and a glossary"></p>

<p align="center"><img src="docs/desktop-quick-panel.png" width="720" alt="Desktop quick panel looking up VTA"></p>

> The desktop screenshots were taken on a Mac. **The Windows build has not been run on Windows yet**; see [Desktop / Windows app](#desktop--windows-app).

## Download

Pre-built **Lite** versions are on the [Releases page](https://github.com/hadiazraq/acronome-kmp/releases/latest):

- **Android** ([`Acronome-android-lite.apk`](https://github.com/hadiazraq/acronome-kmp/releases/latest/download/Acronome-android-lite.apk), Android 8 or newer): open the file on your phone and allow installs from that app when Android asks.
- **Windows** ([`Acronome-windows-lite.msi`](https://github.com/hadiazraq/acronome-kmp/releases/latest/download/Acronome-windows-lite.msi), **preview**): installs for your user, no administrator rights needed. Windows SmartScreen may warn about an unrecognised app because the installer isn't code-signed: choose *More info*, then *Run anyway*. It hasn't been tested on a Windows PC yet.

**Why "Lite"?** The downloads leave out the MEDLINE abbreviation layer (ADAM), which is GPL-licensed and is never redistributed in the Acronome projects. They have about 28,000 entries (hand-checked list and human genes) instead of about 62,000, and no "% of uses" bars. To get the full version, open **Settings → MEDLINE layer → Download** in the app: it downloads ADAM from its public source on your device, checks it against a pinned SHA-256 hash and builds the layer locally (about 3.6 MB). Nothing GPL is bundled in the app. You can also build it yourself: see [Build and run](#build-and-run).

## Features

Everything is shared between Android and desktop, and checked against the Swift app where the logic was ported.

- **Lookup**: abbreviation and term search (English and German), field filter, "did you mean" suggestions, and every meaning ranked by use with its source (hand-checked, human gene, MEDLINE). Ported from `Library.swift`; 6 golden tests compare 60 queries with the Swift app's results.
- **Expand**: paste a text and get a glossary of its abbreviations. Finds "long form (SF)" definitions (Schwartz & Hearst), handles plurals and hyphenated forms, picks the likeliest meaning from context, and copies the glossary or an APA first-use version. Ported from `Expander.swift`; checked token for token on 7 sample texts.
- **My Entries and Cards**: your own abbreviations and Leitner flashcards (ported from `UserStore.swift`). Backup export and import use the **same JSON as the Swift apps and the web page**, so backups move between devices. Bad files are refused without changing anything.
- **AI assistant (optional)**: Explain and Ask with **Claude** (Anthropic API) or **Gemini** (Google AI Studio). Same prompts and error handling as the Swift app; answers are marked "not verified". API keys are stored encrypted (Android Keystore, Windows DPAPI).
- **Design**: the look of the Mac and iPhone apps (see [Look and feel](#look-and-feel)).

44 unit tests run with `./gradlew :shared:desktopTest`. 9 of them need the MEDLINE data and skip when it is absent; 3 check that the app works without it.

## Build and run

Requirements: JDK 17 or newer, and for Android the Android SDK with platform `android-37.0` (the current Compose libraries need it). The Gradle wrapper is included.

```bash
./gradlew :shared:desktopTest           # unit tests
./gradlew :desktopApp:run               # the desktop app (any OS)
./gradlew :androidApp:installDebug      # Android: an emulator must be running, or a phone connected by USB
./gradlew :androidApp:assembleRelease   # signed release APK (see below)
```

Before the first build, copy the data in (see [Data and licences](#data-and-licences)): `scripts/sync-data.sh`.

**Release APK.** `assembleRelease` signs with `signing/acronome-release.jks` using `keystore.properties`. Create your own with `keytool` (both paths are git-ignored) and **back them up**: an Android app can only be updated by an APK signed with the same key. Without them the release build is unsigned. Bump `versionCode` and `versionName` in `androidApp/build.gradle.kts` for each release.

## Data and licences

`core.json` (hand-checked list, MIT) and `hgnc.json` (HGNC symbols, CC0) are in the repo. **`adam.json` (MEDLINE abbreviations, from ADAM, GPL) is not committed**, the same rule as the main Acronome project. Build it there (`python3 scripts/fetch_data.py`), then run `scripts/sync-data.sh` here. Without it the app works with about 28,000 entries. **An APK or installer built with `adam.json` contains that GPL data**, so the GPL's terms apply if you distribute it. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Look and feel

The apps follow the visual language of the Mac and iPhone apps (`Theme.swift`): one teal accent, white cards on a soft grey page with a hairline edge, large bold titles, a pill search bar and segmented control, teal field chips, a source badge, the "DE" German row, the share bar, and line icons ([Feather](https://feathericons.com), MIT) for everything. Phones get compact grouped rows and a floating tab bar. Wide windows get Mac-style result cards with inline actions, a navigation rail, a two-pane Expand view with colour-highlighted text, and a Mac-style quick panel. The shared pieces are `Theme.kt`, `Components.kt` and `Icons.kt`.

## Desktop / Windows app

`desktopApp` is the same shared UI in a desktop shell. Run it on any OS with `./gradlew :desktopApp:run` (add `--args="--quick"` to open the quick panel at start, `--args="--background"` to start in the tray).

- **Quick lookup panel** (port of `QuickPanel.swift`): borderless Spotlight-style window. Type to search, ↑/↓ to choose, **Enter** copies "ABBR — meaning" and closes, **Ctrl+Enter** shows it in the main window, **Ctrl+E** asks the AI assistant, **Esc** or clicking away closes it.
- **Global shortcut** (Windows): `RegisterHotKey` through JNA on its own message-loop thread, default **Ctrl+Alt+Space**, five presets in Settings. It needs no special permission and sees no other keystrokes. On macOS/Linux use the tray icon or the menu shortcut instead.
- **Tray icon**: click for the quick panel; menu for Open / Quit. Closing the main window hides it to the tray so the shortcut keeps working.
- **Layout**: windows wider than 840 dp get a navigation rail instead of the bottom bar.
- **API keys on Windows** are protected with DPAPI (only your Windows account can decrypt them). Elsewhere they are in a private file.
- **Installer**: `./gradlew :desktopApp:packageMsi` (Windows only; needs WiX, which GitHub's `windows-latest` runner has). `.github/workflows/windows.yml` builds it on a Windows runner and uploads the `.msi` as a downloadable artifact on every push. Per-user install, no admin rights. The CI build has **no MEDLINE data** (see below).
- On a Mac with Homebrew's JDK, add `-Pcompose.desktop.packaging.checkJdkVendor=false` to package locally; CI uses Temurin and doesn't need it.

**Verified on a Mac only:** the windows, quick panel, keyboard handling, clipboard, tray and packaged `.app`. **Not verified on Windows:** the global hotkey, DPAPI key storage, foreground-focus handling and the `.msi`. Test those first on a real Windows machine.

## Project layout

| Module | What it is |
|---|---|
| `shared` | All logic and all screens (Compose Multiplatform), plus the JSON data. Targets: Android library and desktop JVM. |
| `androidApp` | Thin Android app: `MainActivity` calls `App()`, with the Keystore, file storage and HTTP. |
| `desktopApp` | Thin desktop app: windows, tray, global shortcut, DPAPI key storage. Packages to `.msi`, `.exe` and `.dmg`. |

Pinned: Kotlin 2.4.21, Compose Multiplatform 1.12.2, AGP 9.5.3, Gradle 9.x. If the first sync fails, the likeliest cause is a plugin-version mismatch; fix the versions in `gradle/libs.versions.toml`.

## Not yet done

- The Claude Code CLI provider (macOS only in the Swift app).
- **The Windows build has not been run on Windows**: the global shortcut, DPAPI key storage, window focus after the shortcut, and the `.msi` installer are untested there. Test those first.
