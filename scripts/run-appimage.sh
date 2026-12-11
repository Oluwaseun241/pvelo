#!/usr/bin/env bash
# Run Pvelo without AppImageLauncher integration.
# Fixes: "Failed to register AppImage in system via libappimage"
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ARCH="$(uname -m)"
case "$ARCH" in
  x86_64|amd64) APPIMAGE_ARCH="x86_64" ;;
  aarch64|arm64) APPIMAGE_ARCH="aarch64" ;;
  *) echo "Unsupported architecture: $ARCH" >&2; exit 1 ;;
esac

APP_DIR="$ROOT/desktopApp/build/compose/binaries/main/appimage"
APPIMAGE="$APP_DIR/Pvelo-${APPIMAGE_ARCH}.AppImage"
RUNTIME="$ROOT/tools/runtime-x86_64"
case "$APPIMAGE_ARCH" in
  aarch64) RUNTIME="$ROOT/tools/runtime-aarch64" ;;
esac

if [[ ! -f "$APPIMAGE" ]]; then
  echo "AppImage not found. Build it first:" >&2
  echo "  ./scripts/build-appimage.sh" >&2
  exit 1
fi

export APPIMAGELAUNCHER_DISABLE=1
export APPIMAGE_EXTRACT_AND_RUN="${APPIMAGE_EXTRACT_AND_RUN:-1}"

# Prefer direct execution with AppImageLauncher disabled.
if [[ -x "$APPIMAGE" ]]; then
  if "$APPIMAGE" "$@" ; then
    exit 0
  fi
fi

echo "Direct AppImage exec failed (often AppImageLauncher/binfmt). Falling back to extract+run…" >&2

if [[ ! -s "$RUNTIME" ]]; then
  echo "Missing type2 runtime at $RUNTIME (re-run ./scripts/build-appimage.sh)" >&2
  exit 1
fi
if ! command -v unsquashfs >/dev/null 2>&1; then
  echo "unsquashfs is required for fallback (package squashfs-tools)." >&2
  exit 1
fi

OFFSET="$(stat -c%s "$RUNTIME")"
EXTRACT_ROOT="${XDG_CACHE_HOME:-$HOME/.cache}/pvelo/appimage-extract-${APPIMAGE_ARCH}"
MARKER="$EXTRACT_ROOT/.payload-mtime"
PAYLOAD_MTIME="$(stat -c%Y "$APPIMAGE")"

if [[ ! -x "$EXTRACT_ROOT/usr/bin/Pvelo" ]] || [[ ! -f "$MARKER" ]] || [[ "$(cat "$MARKER" 2>/dev/null || true)" != "$PAYLOAD_MTIME" ]]; then
  rm -rf "$EXTRACT_ROOT"
  mkdir -p "$EXTRACT_ROOT"
  unsquashfs -o "$OFFSET" -d "$EXTRACT_ROOT" -no-xattrs "$APPIMAGE" >/dev/null
  printf '%s\n' "$PAYLOAD_MTIME" > "$MARKER"
fi

export PATH="$EXTRACT_ROOT/usr/bin:${PATH:-}"
if [[ -d "$EXTRACT_ROOT/usr/lib/pvelo/lib" ]]; then
  export LD_LIBRARY_PATH="$EXTRACT_ROOT/usr/lib/pvelo/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
fi
exec "$EXTRACT_ROOT/usr/bin/Pvelo" "$@"
