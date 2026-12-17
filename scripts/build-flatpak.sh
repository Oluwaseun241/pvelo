#!/usr/bin/env bash
# Assemble Flatpak from the Linux AppImage (or Compose AppDir).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

run_builder() {
  local build_dir="$1"
  local repo_dir="$2"
  local manifest="$3"
  export CCACHE_DISABLE="${CCACHE_DISABLE:-1}"
  if command -v flatpak-builder >/dev/null 2>&1; then
    flatpak-builder --force-clean --user --repo="$repo_dir" "$build_dir" "$manifest"
    return
  fi
  if flatpak info org.flatpak.Builder >/dev/null 2>&1; then
    echo "==> Using org.flatpak.Builder (host flatpak-builder not installed)"
    flatpak run \
      --filesystem="$ROOT" \
      --env=CCACHE_DISABLE=1 \
      --unset-env=CCACHE_DIR \
      --unset-env=CCACHE_BASEDIR \
      org.flatpak.Builder \
      --force-clean --user --disable-rofiles-fuse \
      --repo="$repo_dir" "$build_dir" "$manifest"
    return
  fi
  echo "flatpak-builder is required." >&2
  echo "  sudo dnf install flatpak-builder" >&2
  echo "or:" >&2
  echo "  flatpak --user install -y flathub org.flatpak.Builder" >&2
  exit 1
}

APPIMAGE="$ROOT/desktopApp/build/compose/binaries/main/appimage/Pvelo-x86_64.AppImage"
APP_DIST="$ROOT/desktopApp/build/compose/binaries/main/app/Pvelo"
FLATPAK_DIR="$ROOT/flatpak"
APPDIR="$FLATPAK_DIR/appdir"

if [[ ! -x "$APPIMAGE" && ! -x "$APP_DIST/bin/Pvelo" ]]; then
  echo "==> No AppImage/distributable found — building AppImage first"
  "$ROOT/scripts/build-appimage.sh"
fi

rm -rf "$APPDIR"
mkdir -p "$APPDIR"

if [[ -x "$APPIMAGE" ]]; then
  echo "==> Extracting AppImage into flatpak/appdir"
  EXTRACT_DIR="$(mktemp -d "${TMPDIR:-/tmp}/pvelo-flatpak-extract.XXXXXX")"
  cleanup() { rm -rf "$EXTRACT_DIR"; }
  trap cleanup EXIT
  (
    cd "$EXTRACT_DIR"
    export APPIMAGELAUNCHER_DISABLE=1
    # Prefer extract-and-run layout without executing the full app.
    if APPIMAGE_EXTRACT_AND_RUN=1 "$APPIMAGE" --appimage-extract >/dev/null 2>&1; then
      cp -a squashfs-root/. "$APPDIR/"
    else
      # AppImageLauncher/binfmt can reject --appimage-extract; unsquash at type2 offset.
      RUNTIME="$ROOT/tools/runtime-x86_64"
      if [[ -s "$RUNTIME" ]] && command -v unsquashfs >/dev/null 2>&1; then
        echo "==> Extracting AppImage via unsquashfs at runtime offset"
        unsquashfs -o "$(stat -c%s "$RUNTIME")" -d squashfs-root -no-xattrs "$APPIMAGE" >/dev/null
        cp -a squashfs-root/. "$APPDIR/"
      elif [[ -x "$APP_DIST/bin/Pvelo" ]]; then
        echo "Could not extract AppImage; falling back to Compose distributable." >&2
        cp -a "$APP_DIST/." "$APPDIR/"
      else
        echo "Could not extract AppImage and no Compose distributable found." >&2
        exit 1
      fi
    fi
  )
  trap - EXIT
  rm -rf "$EXTRACT_DIR"
else
  echo "==> Copying Compose distributable into flatpak/appdir"
  cp -a "$APP_DIST/." "$APPDIR/"
fi

chmod +x "$FLATPAK_DIR/pvelo-wrapper.sh"

BUILD_DIR="$ROOT/build/flatpak"
REPO_DIR="$ROOT/build/flatpak-repo"
rm -rf "$BUILD_DIR" "$FLATPAK_DIR/.flatpak-builder"
mkdir -p "$BUILD_DIR" "$REPO_DIR"

echo "==> flatpak-builder"
run_builder "$BUILD_DIR" "$REPO_DIR" "$FLATPAK_DIR/com.pvelo.Pvelo.yml"

echo "==> Installing for current user"
flatpak --user remote-delete --force pvelo-local 2>/dev/null || true
flatpak --user remote-add --no-gpg-verify --if-not-exists pvelo-local "$REPO_DIR"
# Always reinstall so finish-args / runtime bumps replace a prior local build.
flatpak --user uninstall -y com.pvelo.Pvelo 2>/dev/null || true
flatpak --user install -y pvelo-local com.pvelo.Pvelo

echo
echo "Run with: flatpak run com.pvelo.Pvelo"
echo "Video codecs: org.freedesktop.Platform.codecs-extra//25.08 (usually auto with the runtime)"
