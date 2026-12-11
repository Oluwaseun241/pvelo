# Pvelo

Offline-first file compression for Android, iOS, and Desktop (Windows / Linux / macOS), built with **Kotlin Multiplatform** and **Compose Multiplatform**.

## Modules

| Module | Role |
|--------|------|
| `domain` | Models, use cases, engine contracts |
| `engines` | Strategy engines (image / PDF / ZIP / video / office) |
| `data` | SQLDelight history & preferences, in-memory job queue |
| `shared` | Compose UI + navigation + platform wiring |
| `androidApp` | Android entry |
| `desktopApp` | Compose Desktop entry |
| `iosApp` | Xcode / SwiftUI host notes |

Package root: `com.pvelo`

## Prerequisites

- JDK **17 or 21** (avoid atypical version strings like `25.0.5.1` until Kotlin supports them)
- Android SDK (for `androidApp`)
- Xcode + macOS (for iOS framework / app)
- Optional: **ffmpeg** for Desktop video (system install or vendored — see packaging)

If Gradle fails on startup with `IllegalArgumentException: 25.0.5.1`, set JDK 17 in `gradle.properties`:

```properties
org.gradle.java.home=/path/to/jdk-17
```

## Run

```bash
# Desktop
./gradlew :desktopApp:run

# Android debug APK / install
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:installDebug
```

iOS: see [iosApp/README.md](iosApp/README.md). Native targets are disabled automatically on Linux.

### Desktop packaging

```bash
# Optional: download static ffmpeg into tools/ffmpeg (bundled into AppImage)
./scripts/vendor-ffmpeg.sh

# AppImage (Linux)
./scripts/build-appimage.sh

# Unpacked app + uber-jar
./gradlew :desktopApp:createDistributable :desktopApp:packageUberJarForCurrentOS

# All-in-one helper (distributable, uber-jar attempt, AppImage)
./scripts/package-desktop.sh

# Flatpak (needs flatpak-builder; uses the AppImage/distributable)
./scripts/build-flatpak.sh
```

AppImage output: `desktopApp/build/compose/binaries/main/appimage/Pvelo-x86_64.AppImage`  
Safe launcher (bypasses AppImageLauncher): `desktopApp/build/compose/binaries/main/appimage/run-pvelo.sh`  
Or: `./scripts/run-appimage.sh`

If double-click shows **Failed to register AppImage in system via libappimage**, your system AppImageLauncher cannot integrate this image. Use the safe launcher above (sets `APPIMAGELAUNCHER_DISABLE=1`), or run:

```bash
APPIMAGELAUNCHER_DISABLE=1 ./desktopApp/build/compose/binaries/main/appimage/Pvelo-x86_64.AppImage
```

Unpacked app: `desktopApp/build/compose/binaries/main/app/Pvelo/bin/Pvelo`  
Uber-jar: under `desktopApp/build/compose/jars/`  
Flatpak id: `com.pvelo.Pvelo` (`flatpak run com.pvelo.Pvelo`)

Native installers (`packageDeb` / Dmg / Msi) need a JDK whose `jpackage` supports that type — some Temurin builds only support `app-image`.

**ffmpeg resolution order:** `PVELO_FFMPEG` → bundled AppImage/`tools/ffmpeg` binary → Flatpak `ffmpeg-full` extension → system `PATH`.

## Shell flow

1. **Home** — add files (native picker on Desktop/Android/iOS) or load demo files; merge PDFs/images when eligible  
2. **Compress** — presets with measured size probe, type-aware options  
3. **Settings** — theme  
4. **Progress** — batch jobs with cancel  
5. **Results** — output paths and status  
6. **History** — SQLDelight-backed local log  

### Compression engines

- **Images** — JPEG/PNG/WebP recompression + optional downscale; Desktop HEIC/AVIF via `heif-convert` / ImageMagick / ffmpeg helpers  
- **ZIP** — Deflate packaging / recompression  
- **PDF** — embedded image recompression + metadata strip (PDFBox); merge PDFs/images → one PDF  
- **Video** — Desktop ffmpeg (auto encoder); Android Media3 Transformer; iOS AVAssetExportSession  
- **Office** — DOCX/PPTX/XLSX embedded-media recompression  
- **Custom preset** — target size (MB) with iterative tighten-down  
- **Output options** — image JPEG/PNG/WebP, video MP4/WebM, optional strip-audio  

Desktop file picking prefers **native dialogs** (`kdialog` on KDE, `zenity` elsewhere), with a FlatLaf Swing fallback. Cancel closes a single dialog (no cascade). Video progress uses real ffmpeg/`ffprobe` timing when available.

Desktop also supports **drag-and-drop** onto the home screen and **Open folder** from Results.

Outputs land under the platform output directory (`~/Pvelo/output` on Desktop). Originals are never modified. Use **Demo files** for a quick smoke test (image + PDF + zip + video when `ffmpeg` is available).

## Privacy

- No internet permission on Android  
- No account / cloud upload  
- All processing is local  

## Platform notes

- **iOS** — UIDocumentPicker for Add files; UIImage (incl. HEIC), ZIP, PDFKit, Office media rewrite, AVAssetExportSession video (build on macOS)  
- **Android** — ImageDecoder for HEIC/HEIF/AVIF where the device supports it  
- **Desktop** — ImageIO plus optional native helpers for HEIC/AVIF; ffmpeg for video  
