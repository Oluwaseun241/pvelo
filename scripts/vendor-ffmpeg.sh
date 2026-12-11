#!/usr/bin/env bash
# Download a static ffmpeg/ffprobe into tools/ffmpeg and optionally stage into the AppImage AppDir.
# Used by build-appimage.sh when present.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

ARCH="$(uname -m)"
case "$ARCH" in
  x86_64|amd64) ASSET_ARCH="amd64" ;;
  aarch64|arm64) ASSET_ARCH="arm64" ;;
  *)
    echo "Unsupported architecture for vendored ffmpeg: $ARCH" >&2
    exit 1
    ;;
esac

DEST="$ROOT/tools/ffmpeg"
mkdir -p "$DEST"

# John van Sickle static builds — widely used for AppImage bundling.
BASE="https://johnvansickle.com/ffmpeg/releases"
ARCHIVE="ffmpeg-release-${ASSET_ARCH}-static.tar.xz"
URL="$BASE/$ARCHIVE"
TMP="$(mktemp -d "${TMPDIR:-/tmp}/pvelo-ffmpeg.XXXXXX")"
cleanup() { rm -rf "$TMP"; }
trap cleanup EXIT

if [[ -x "$DEST/ffmpeg" && -x "$DEST/ffprobe" ]]; then
  echo "Vendored ffmpeg already present: $DEST/ffmpeg"
  "$DEST/ffmpeg" -version | head -n1
  exit 0
fi

echo "==> Downloading $URL"
wget -q --show-progress -O "$TMP/$ARCHIVE" "$URL"
tar -xJf "$TMP/$ARCHIVE" -C "$TMP"
FOUND_FFMPEG="$(find "$TMP" -type f -name ffmpeg | head -n1)"
FOUND_FFPROBE="$(find "$TMP" -type f -name ffprobe | head -n1)"
if [[ -z "$FOUND_FFMPEG" || -z "$FOUND_FFPROBE" ]]; then
  echo "ffmpeg/ffprobe missing from archive" >&2
  exit 1
fi
install -m755 "$FOUND_FFMPEG" "$DEST/ffmpeg"
install -m755 "$FOUND_FFPROBE" "$DEST/ffprobe"
echo "Installed:"
ls -lh "$DEST/ffmpeg" "$DEST/ffprobe"
"$DEST/ffmpeg" -version | head -n1
