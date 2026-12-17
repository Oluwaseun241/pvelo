#!/usr/bin/env bash
# Build a Linux AppImage for Pvelo from the Compose Desktop distributable.
# Uses mksquashfs + AppImage type2 runtime (no FUSE required).
#
# On systems with AppImageLauncher, registration can fail on exotic squashfs
# options — we use gzip + no-xattrs for broader libappimage compatibility.
# You can always run with: APPIMAGELAUNCHER_DISABLE=1 ./Pvelo-*.AppImage
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

ARCH="$(uname -m)"
case "$ARCH" in
  x86_64|amd64)
    APPIMAGE_ARCH="x86_64"
    RUNTIME_ASSET="runtime-x86_64"
    ;;
  aarch64|arm64)
    APPIMAGE_ARCH="aarch64"
    RUNTIME_ASSET="runtime-aarch64"
    ;;
  *)
    echo "Unsupported architecture: $ARCH" >&2
    exit 1
    ;;
esac

if ! command -v mksquashfs >/dev/null 2>&1; then
  echo "mksquashfs is required (package squashfs-tools)." >&2
  exit 1
fi

export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-17-amd64-linux.2}"
if [[ ! -x "${JAVA_HOME}/bin/java" ]]; then
  echo "Set JAVA_HOME to a JDK 17+ install before packaging." >&2
  exit 1
fi
export PATH="$JAVA_HOME/bin:$PATH"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/.gradle}"
export APPIMAGELAUNCHER_DISABLE=1

echo "==> Creating Compose Desktop distributable"
./gradlew :desktopApp:createDistributable --no-daemon

APP_SRC="$ROOT/desktopApp/build/compose/binaries/main/app/Pvelo"
if [[ ! -x "$APP_SRC/bin/Pvelo" ]]; then
  echo "Missing distributable launcher at $APP_SRC/bin/Pvelo" >&2
  exit 1
fi

OUT_DIR="$ROOT/desktopApp/build/compose/binaries/main/appimage"
mkdir -p "$OUT_DIR"
OUT="$OUT_DIR/Pvelo-${APPIMAGE_ARCH}.AppImage"
WRAPPER="$OUT_DIR/run-pvelo.sh"

TOOLS_DIR="$ROOT/tools"
mkdir -p "$TOOLS_DIR"
RUNTIME="$TOOLS_DIR/${RUNTIME_ASSET}"
# Pin: type2-runtime continuous build captured 2025-10-19 (sha256 below).
RUNTIME_URL="https://github.com/AppImage/type2-runtime/releases/download/continuous/${RUNTIME_ASSET}"
RUNTIME_SHA256_X86_64="617aa77314d57c8b8e4fae9c3f0b35af7b30d5529cb69e98f64f92510ed98a46"

verify_runtime() {
  local expected=""
  case "$RUNTIME_ASSET" in
    runtime-x86_64) expected="$RUNTIME_SHA256_X86_64" ;;
    *)
      echo "No pinned checksum for $RUNTIME_ASSET — skipping hash verify" >&2
      return 0
      ;;
  esac
  local actual
  actual="$(sha256sum "$RUNTIME" | awk '{print $1}')"
  if [[ "$actual" != "$expected" ]]; then
    echo "AppImage runtime checksum mismatch for $RUNTIME" >&2
    echo "  expected: $expected" >&2
    echo "  actual:   $actual" >&2
    echo "Delete $RUNTIME and re-run, or update RUNTIME_SHA256_* in this script." >&2
    exit 1
  fi
}

if [[ ! -s "$RUNTIME" ]]; then
  echo "==> Downloading AppImage type2 runtime"
  wget -q --show-progress -O "$RUNTIME" "$RUNTIME_URL"
  chmod +x "$RUNTIME"
fi
verify_runtime

STAGE="$(mktemp -d "${TMPDIR:-/tmp}/pvelo-appdir.XXXXXX")"
SQUASH="$OUT_DIR/Pvelo.squashfs"
cleanup() {
  rm -rf "$STAGE"
  rm -f "$SQUASH"
}
trap cleanup EXIT

echo "==> Assembling AppDir"
mkdir -p \
  "$STAGE/usr/bin" \
  "$STAGE/usr/share/applications" \
  "$STAGE/usr/share/icons/hicolor/256x256/apps"

# Compose payload under usr/lib/pvelo so bin/ stays clean for Exec lookup.
mkdir -p "$STAGE/usr/lib/pvelo"
cp -a "$APP_SRC/." "$STAGE/usr/lib/pvelo/"

# Optional vendored ffmpeg (./scripts/vendor-ffmpeg.sh).
if [[ -x "$ROOT/tools/ffmpeg/ffmpeg" ]]; then
  echo "==> Bundling vendored ffmpeg into AppImage"
  install -m755 "$ROOT/tools/ffmpeg/ffmpeg" "$STAGE/usr/bin/ffmpeg"
  if [[ -x "$ROOT/tools/ffmpeg/ffprobe" ]]; then
    install -m755 "$ROOT/tools/ffmpeg/ffprobe" "$STAGE/usr/bin/ffprobe"
  fi
elif command -v ffmpeg >/dev/null 2>&1; then
  echo "==> No tools/ffmpeg vendor copy; AppImage will use host ffmpeg at runtime"
else
  echo "==> Warning: ffmpeg not vendored and not on PATH — video compression will need ffmpeg installed"
fi

# Stable launcher name on PATH inside the image.
cat > "$STAGE/usr/bin/Pvelo" <<'EOF'
#!/bin/sh
set -eu
HERE="$(dirname "$(readlink -f "$0")")"
PAYLOAD="$(cd "$HERE/../lib/pvelo" && pwd)"
export PATH="$HERE:${PATH:-}"
if [ -x "$HERE/ffmpeg" ]; then
  export PVELO_FFMPEG="$HERE/ffmpeg"
fi
if [ -x "$HERE/ffprobe" ]; then
  export PVELO_FFPROBE="$HERE/ffprobe"
fi
if [ -d "$PAYLOAD/lib" ]; then
  export LD_LIBRARY_PATH="$PAYLOAD/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
fi
exec "$PAYLOAD/bin/Pvelo" "$@"
EOF
chmod +x "$STAGE/usr/bin/Pvelo"

ICON_CANDIDATES=(
  "$ROOT/branding/pvelo-icon-256.png"
  "$ROOT/branding/pvelo-logo.png"
  "$ROOT/desktopApp/icons/pvelo-256.png"
  "$ROOT/desktopApp/icons/pvelo.png"
  "$APP_SRC/lib/Pvelo.png"
)
ICON_SRC=""
for candidate in "${ICON_CANDIDATES[@]}"; do
  if [[ -f "$candidate" ]]; then
    ICON_SRC="$candidate"
    break
  fi
done
if [[ -n "$ICON_SRC" ]]; then
  cp "$ICON_SRC" "$STAGE/pvelo.png"
  cp "$ICON_SRC" "$STAGE/usr/share/icons/hicolor/256x256/apps/pvelo.png"
else
  python3 - <<'PY' "$STAGE/pvelo.png"
from pathlib import Path
import struct, zlib, sys
path = Path(sys.argv[1])
w = h = 256
raw = b"".join(b"\x00" + bytes([12, 24, 38, 255]) * w for _ in range(h))

def chunk(tag: bytes, data: bytes) -> bytes:
    return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xffffffff)

path.write_bytes(
    b"\x89PNG\r\n\x1a\n"
    + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
    + chunk(b"IDAT", zlib.compress(raw, 9))
    + chunk(b"IEND", b"")
)
PY
  cp "$STAGE/pvelo.png" "$STAGE/usr/share/icons/hicolor/256x256/apps/pvelo.png"
fi
ln -sfn pvelo.png "$STAGE/.DirIcon"

DESKTOP_BODY='[Desktop Entry]
Type=Application
Name=Pvelo
Comment=Offline file compression
Exec=Pvelo %F
Icon=pvelo
Terminal=false
Categories=Utility;Compression;
StartupWMClass=Pvelo
MimeType=inode/directory;
X-AppImage-Version=1.0.0
'

printf '%s\n' "$DESKTOP_BODY" > "$STAGE/pvelo.desktop"
printf '%s\n' "$DESKTOP_BODY" > "$STAGE/usr/share/applications/pvelo.desktop"

cat > "$STAGE/AppRun" <<'EOF'
#!/bin/sh
set -eu
HERE="$(dirname "$(readlink -f "$0")")"
export PATH="$HERE/usr/bin:${PATH:-}"
exec "$HERE/usr/bin/Pvelo" "$@"
EOF
chmod +x "$STAGE/AppRun"

echo "==> Squashing AppDir (gzip for AppImageLauncher/libappimage)"
rm -f "$SQUASH"
mksquashfs "$STAGE" "$SQUASH" \
  -root-owned \
  -noappend \
  -no-xattrs \
  -comp gzip \
  -b 128K \
  -mkfs-time 0 \
  >/dev/null

echo "==> Embedding type2 runtime → $OUT"
rm -f "$OUT"
cat "$RUNTIME" "$SQUASH" > "$OUT"
chmod +x "$OUT"

# Sidecar launcher that bypasses AppImageLauncher registration failures.
cat > "$WRAPPER" <<EOF
#!/usr/bin/env bash
# Bypass AppImageLauncher ("Failed to register AppImage in system via libappimage").
set -euo pipefail
DIR="\$(cd "\$(dirname "\$0")" && pwd)"
ROOT="\$(cd "\$DIR/../../../../.." && pwd)"
if [[ -x "\$ROOT/scripts/run-appimage.sh" ]]; then
  exec "\$ROOT/scripts/run-appimage.sh" "\$@"
fi
export APPIMAGELAUNCHER_DISABLE=1
export APPIMAGE_EXTRACT_AND_RUN=1
exec "\$DIR/Pvelo-${APPIMAGE_ARCH}.AppImage" "\$@"
EOF
chmod +x "$WRAPPER"

python3 - <<'PY' "$OUT" "$RUNTIME"
import pathlib, sys
path = pathlib.Path(sys.argv[1])
runtime = pathlib.Path(sys.argv[2])
data = path.read_bytes()
if data[:4] != b"\x7fELF":
    raise SystemExit("AppImage missing ELF runtime header")
# type2 layout: ELF runtime bytes, then squashfs. Searching for "hsqs" inside
# the runtime can hit a false positive (e.g. offset ~194k); use runtime size.
off = runtime.stat().st_size
if len(data) <= off or data[off:off + 4] != b"hsqs":
    raise SystemExit(
        f"AppImage missing squashfs payload at runtime boundary {off}"
    )
print(f"OK runtime+squashfs@{off}, size={path.stat().st_size} bytes")
PY

echo
echo "AppImage ready: $OUT"
echo "Safe launcher:  $WRAPPER"
ls -lh "$OUT" "$WRAPPER"
echo
echo "If double-click shows 'Failed to register AppImage', run:"
echo "  $WRAPPER"
echo "or:"
echo "  APPIMAGELAUNCHER_DISABLE=1 \"$OUT\""
echo
if [[ -x "$STAGE/usr/bin/ffmpeg" ]] || [[ -x "$ROOT/tools/ffmpeg/ffmpeg" ]]; then
  echo "Note: ffmpeg is bundled in this AppImage (or will be on rebuild after vendor-ffmpeg)."
else
  echo "Note: video compression needs ffmpeg — run ./scripts/vendor-ffmpeg.sh before packaging, or install on host."
fi
