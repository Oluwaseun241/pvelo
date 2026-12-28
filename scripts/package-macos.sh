#!/usr/bin/env bash
# Build macOS desktop packages for Pvelo (Pvelo.app + DMG).
# Requires JDK 17/21 with jpackage and Xcode Command Line Tools.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if [[ "$(uname -s)" != "Darwin" ]]; then
  echo "package-macos.sh must run on macOS." >&2
  exit 1
fi

if [[ -z "${JAVA_HOME:-}" ]]; then
  if /usr/libexec/java_home -v 17 >/dev/null 2>&1; then
    JAVA_HOME="$(/usr/libexec/java_home -v 17)"
  elif /usr/libexec/java_home >/dev/null 2>&1; then
    JAVA_HOME="$(/usr/libexec/java_home)"
  fi
fi

if [[ -z "${JAVA_HOME:-}" || ! -x "$JAVA_HOME/bin/java" ]]; then
  echo "Set JAVA_HOME to a JDK 17+ install that includes jpackage." >&2
  exit 1
fi
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"

if [[ ! -x "$JAVA_HOME/bin/jpackage" ]]; then
  echo "jpackage is missing from $JAVA_HOME. Install a full JDK 17 or 21 (Temurin recommended)." >&2
  exit 1
fi

echo "==> Unpacked macOS app"
./gradlew :desktopApp:createDistributable --no-daemon

echo "==> DMG"
./gradlew :desktopApp:packageDmg --no-daemon

DIST="$ROOT/desktopApp/build/compose/binaries/main"
echo
echo "Artifacts under: $DIST"
find "$DIST" -maxdepth 3 \( -name 'Pvelo.app' -o -name '*.dmg' \) -print 2>/dev/null || true

echo
echo "Unsigned builds are blocked by Gatekeeper until you sign and notarize with an Apple Developer ID."
echo "Video compression needs ffmpeg: brew install ffmpeg"
echo "Done."
