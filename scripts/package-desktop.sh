#!/usr/bin/env bash
# Build Desktop distributables. Video compression expects system ffmpeg at runtime.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

case "$(uname -s)" in
  Darwin)
    exec "$ROOT/scripts/package-macos.sh" "$@"
    ;;
  MINGW*|MSYS*|CYGWIN*)
    echo "On Windows run: powershell -File scripts/package-windows.ps1" >&2
    exit 1
    ;;
esac

export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-17-amd64-linux.2}"
if [[ ! -x "$JAVA_HOME/bin/java" ]]; then
  echo "Set JAVA_HOME to a JDK 17+ install before packaging." >&2
  exit 1
fi
export PATH="$JAVA_HOME/bin:$PATH"

echo "==> Unpacked app + uber-jar (works on all JDKs)"
./gradlew :desktopApp:createDistributable :desktopApp:packageUberJarForCurrentOS --no-daemon

DIST="$ROOT/desktopApp/build/compose/binaries/main"
echo
echo "Looking for installer packages for this OS…"
if ./gradlew :desktopApp:packageDistributionForCurrentOS --no-daemon; then
  echo "Installer packaging succeeded."
else
  echo
  echo "Note: packageDistributionForCurrentOS failed."
  echo "Some JDKs (including certain Temurin 17 builds) ship jpackage without deb/rpm support."
  echo "The unpacked app and uber-jar above are still usable."
fi

echo
echo "Artifacts under: $DIST"
find "$DIST" -maxdepth 4 -type f \( \
  -name '*.deb' -o -name '*.dmg' -o -name '*.msi' -o -name '*.exe' -o -name '*.jar' -o -name 'Pvelo' \
\) -print 2>/dev/null || true
find "$ROOT/desktopApp/build/compose/jars" -type f -name '*.jar' -print 2>/dev/null || true

APPDIR="$(find "$DIST" -type d -path '*/Pvelo' 2>/dev/null | head -n1 || true)"
if [[ -n "${APPDIR:-}" && -d "$APPDIR" ]]; then
  echo
  echo "Unpacked app: $APPDIR"
  echo "Run with: \"$APPDIR/bin/Pvelo\""
fi

echo
if [[ ! -x "$ROOT/tools/ffmpeg/ffmpeg" ]]; then
  echo "Optional: vendor static ffmpeg for AppImage bundling"
  echo "  ./scripts/vendor-ffmpeg.sh"
  echo "Or install system ffmpeg:"
  echo "  Fedora:  sudo dnf install ffmpeg"
  echo "  Debian:  sudo apt install ffmpeg"
  echo "  macOS:   brew install ffmpeg"
else
  echo "Vendored ffmpeg found at tools/ffmpeg — will be bundled into AppImage"
fi

echo
echo "==> Building AppImage"
"$ROOT/scripts/build-appimage.sh"

echo
echo "Optional Flatpak (needs flatpak-builder):"
echo "  ./scripts/build-flatpak.sh"

echo "Done."
