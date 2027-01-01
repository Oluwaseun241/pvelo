# Changelog

## Unreleased

### Added
- GitHub Releases downloads for Linux, Windows, and macOS desktop builds
- Windows MSI/EXE and macOS DMG packaging scripts
- Desktop icons for Windows (`.ico`) and macOS (`.icns`)
- GitHub Actions workflow for Linux, Windows, and macOS desktop builds
- Native Windows file picker; `ffmpeg.exe` lookup on Windows

### Changed
- Desktop packages keep only the current OS/CPU `sqlite-jdbc` native library
- GitHub Actions desktop artifacts ship the Linux app, Windows MSI/EXE, and macOS DMG without duplicate unpacked copies

### Fixed
- Desktop CI Android SDK setup (`setup-android@v4`; the removed `tools` package is no longer requested)
- Flatpak now grants X11 so the Compose Desktop window can open on Wayland sessions

### Removed
- Demo-file import shortcut. Home now uses the native picker (and drag-and-drop on desktop).
- Unused Compose Material 2 (`material-desktop`) from desktop packages

## 1.0.0 — 2026-12-17

First public Linux beta (AppImage + Flatpak) with Android debug/release packaging hooks.

### Added
- Offline compression for images, PDF, ZIP, Office media, and video
- PDF/image merge
- Local history and theme settings
- Optional “Measure exact size” probe
- Linux AppImage and Flatpak (`com.pvelo.Pvelo`) packages
- Android adaptive launcher icon

### Privacy / packaging
- Documented privacy policy (`docs/PRIVACY.md`)
- Proprietary license (`LICENSE`)
- Flatpak on Freedesktop Platform 25.08 with narrowed filesystem grants
