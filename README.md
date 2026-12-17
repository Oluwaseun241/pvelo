# Pvelo

Offline-first file compression for **Linux** and **Android**, built with Kotlin
Multiplatform and Compose Multiplatform.

> **Public beta status:** Linux AppImage + Flatpak are the supported desktop
> channels. Android release packaging is available; Play Store listing is not
> published yet. iOS / macOS / Windows hosts exist in the tree but are **not**
> part of this launch.

## Modules

| Module | Role |
|--------|------|
| `domain` | Models, use cases, engine contracts |
| `engines` | Strategy engines (image / PDF / ZIP / video / office) |
| `data` | SQLDelight history & preferences, in-memory job queue |
| `shared` | Compose UI + navigation + platform wiring |
| `androidApp` | Android entry |
| `desktopApp` | Compose Desktop entry |
| `iosApp` | Experimental iOS notes (not shipping) |

Package / application ids: `com.pvelo.*` (Android app id `com.pvelo.app`)

Version: see [`version.properties`](version.properties) · changelog: [`CHANGELOG.md`](CHANGELOG.md)

## Prerequisites

- JDK **17 or 21**
- Android SDK (for `androidApp`)
- Optional: **ffmpeg** for Desktop video (system install or vendored — see packaging)

If Gradle fails on startup with an unsupported JDK version string, set JDK 17 in
`gradle.properties`:

```properties
org.gradle.java.home=/path/to/jdk-17
```

## Run

```bash
# Desktop (shows Demo files for local smoke)
./gradlew :desktopApp:run

# Android debug
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:installDebug
```

### Desktop packaging (Linux public beta)

```bash
# Optional: download static ffmpeg into tools/ffmpeg (bundled into AppImage)
./scripts/vendor-ffmpeg.sh

# AppImage
./scripts/build-appimage.sh

# Flatpak (host flatpak-builder or Flathub org.flatpak.Builder)
./scripts/build-flatpak.sh
flatpak run com.pvelo.Pvelo
```

AppImage: `desktopApp/build/compose/binaries/main/appimage/Pvelo-x86_64.AppImage`  
Safe launcher: `./scripts/run-appimage.sh` (or `run-pvelo.sh` next to the AppImage)

If AppImageLauncher fails to register the image:

```bash
APPIMAGELAUNCHER_DISABLE=1 ./desktopApp/build/compose/binaries/main/appimage/Pvelo-x86_64.AppImage
```

**ffmpeg resolution:** `PVELO_FFMPEG` → bundled AppImage/`tools/ffmpeg` → Flatpak
codecs / vendored binary → system `PATH`.

### Android release hooks

```bash
# Unsigned/local release assemble (or signed when env keystore is set)
export PVELO_STORE_FILE=/path/to/keystore.jks
export PVELO_STORE_PASSWORD=…
export PVELO_KEY_ALIAS=…
export PVELO_KEY_PASSWORD=…
./gradlew :androidApp:assembleRelease
# Play upload later: :androidApp:bundleRelease
```

## Shell flow

1. **Home** — add files (native picker); Demo files only in debug / `./gradlew :desktopApp:run`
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
- **Android** — ImageDecoder for HEIC/HEIF/AVIF where the device supports it; Auto Backup disabled
- **iOS / macOS / Windows** — experimental / not in this public beta
