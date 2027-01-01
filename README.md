# Pvelo

Offline-first file compression for **PC and laptop** — Linux, Windows, and macOS —
built with Kotlin Multiplatform and Compose Multiplatform.

> **Focus:** desktop builds first. Android packaging exists in the tree; Play
> Store listing is not published yet. iOS is experimental and not part of this
> desktop push.

## Modules

| Module | Role |
|--------|------|
| `domain` | Models, use cases, engine contracts |
| `engines` | Strategy engines (image / PDF / ZIP / video / office) |
| `data` | SQLDelight history & preferences, in-memory job queue |
| `shared` | Compose UI + navigation + platform wiring |
| `desktopApp` | Compose Desktop entry (Linux / Windows / macOS) |
| `androidApp` | Android entry |
| `iosApp` | Experimental iOS notes (not shipping) |

Package / application ids: `com.pvelo.*` (Android app id `com.pvelo.app`)

Version: see [`version.properties`](version.properties) · changelog: [`CHANGELOG.md`](CHANGELOG.md)

## Download

Get the desktop builds from [GitHub Releases](https://github.com/Oluwaseun241/pvelo/releases):

| OS | File |
|----|------|
| Linux | `Pvelo-1.0.0-linux-x86_64.AppImage` or `pvelo_1.0.0-1_amd64.deb` |
| Windows | `Pvelo-1.0.0.msi` or `Pvelo-1.0.0.exe` |
| macOS | `Pvelo-1.0.0.dmg` |

Linux AppImage: `chmod +x Pvelo-1.0.0-linux-x86_64.AppImage` then run it.  
Windows and macOS builds are unsigned, so SmartScreen / Gatekeeper may warn until the apps are signed.  
Video compression needs [ffmpeg](https://ffmpeg.org/) installed on the machine.

## Prerequisites

- JDK **17 or 21** with `jpackage` (Temurin recommended)
- Optional: **ffmpeg** for Desktop video
- Windows installers: [WiX Toolset 3.x](https://wixtoolset.org/)
- macOS packages: Xcode Command Line Tools
- Android SDK only if you build `androidApp`

If Gradle fails on startup with an unsupported JDK version string, set JDK 17 in
`gradle.properties`:

```properties
org.gradle.java.home=/path/to/jdk-17
```

## Run (any desktop OS)

```bash
# Linux / macOS
./gradlew :desktopApp:run

# Windows
gradlew.bat :desktopApp:run
```

Package **on the target OS**. A Linux machine cannot emit a Windows `.msi` or
macOS `.dmg`.

### Linux

```bash
# Optional: download static ffmpeg into tools/ffmpeg (bundled into AppImage)
./scripts/vendor-ffmpeg.sh

./scripts/build-appimage.sh
./scripts/build-flatpak.sh
flatpak run com.pvelo.Pvelo
```

AppImage: `desktopApp/build/compose/binaries/main/appimage/Pvelo-x86_64.AppImage`  
Safe launcher: `./scripts/run-appimage.sh` (or `run-pvelo.sh` next to the AppImage)

If AppImageLauncher fails to register the image:

```bash
APPIMAGELAUNCHER_DISABLE=1 ./desktopApp/build/compose/binaries/main/appimage/Pvelo-x86_64.AppImage
```

### Windows

```powershell
powershell -File scripts/package-windows.ps1
```

Outputs:

- Unpacked app: `desktopApp\build\compose\binaries\main\app\Pvelo\Pvelo.exe`
- MSI: `desktopApp\build\compose\binaries\main\msi\`
- EXE installer: `desktopApp\build\compose\binaries\main\exe\`

Unsigned installers trigger SmartScreen until they are code-signed.

### macOS

```bash
./scripts/package-macos.sh
```

Outputs:

- App bundle: `desktopApp/build/compose/binaries/main/app/Pvelo.app`
- DMG: `desktopApp/build/compose/binaries/main/dmg/`

Build on the Mac you care about: Apple Silicon produces an arm64 app; Intel
produces x64. Unsigned DMGs are blocked by Gatekeeper until signed and notarized.

`./scripts/package-desktop.sh` dispatches to the macOS script on a Mac, and
keeps the Linux AppImage path on Linux.

Rebuild Windows/macOS icons after logo changes:

```bash
./scripts/generate-desktop-icons.sh
```

**ffmpeg resolution:** `PVELO_FFMPEG` → bundled AppImage/`tools/ffmpeg` → Flatpak
codecs / vendored binary → system `PATH` (`ffmpeg.exe` on Windows).

GitHub Actions workflow [`.github/workflows/desktop.yml`](.github/workflows/desktop.yml)
builds Linux, Windows, and macOS desktop artifacts: the unpacked Linux app
(plus `.deb` when packaging succeeds), Windows MSI/EXE installers, and a macOS DMG.

### Android (secondary)

```bash
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:installDebug

export PVELO_STORE_FILE=/path/to/keystore.jks
export PVELO_STORE_PASSWORD=…
export PVELO_KEY_ALIAS=…
export PVELO_KEY_PASSWORD=…
./gradlew :androidApp:assembleRelease
```

## Shell flow

1. **Home** — add files (native picker; drag & drop on desktop)
2. **Compress** — presets, optional Measure exact size, type-aware options
3. **Settings** — theme
4. **Progress** / **Results** / **History** — local only

### Compression engines

- **Images** — JPEG/PNG/WebP (+ Desktop HEIC helpers when available)
- **ZIP** — Deflate packaging / recompression
- **PDF** — embedded image recompression + merge PDFs/images → one PDF
- **Video** — Desktop ffmpeg; Android Media3 Transformer
- **Office** — DOCX/PPTX/XLSX embedded-media recompression

Outputs land under the platform output directory (`~/Pvelo/output` on Desktop).
Originals are never modified.

## Privacy & license

- [Privacy policy](docs/PRIVACY.md) — processing is local; no Pvelo cloud upload
- [LICENSE](LICENSE) — proprietary; personal / internal use of binaries

## Platform notes

- **Linux** — AppImage + Flatpak (Freedesktop 25.08); drag-and-drop; native pickers
- **Windows** — MSI / EXE via `jpackage` + WiX; native file dialog
- **macOS** — `.app` + DMG; native file dialog
- **Android** — ImageDecoder for HEIC/HEIF/AVIF where the device supports it; Auto Backup disabled
- **iOS** — experimental / not in this desktop-first push
