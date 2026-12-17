# Flatpak

Needs either host `flatpak-builder` (`sudo dnf install flatpak-builder`) or the Flathub app `org.flatpak.Builder` (no sudo).

1. Build an AppImage (optionally vendor ffmpeg first):

```bash
./scripts/vendor-ffmpeg.sh   # optional
./scripts/build-appimage.sh
```

2. Install the Freedesktop runtime/SDK once (25.08 matches `com.pvelo.Pvelo.yml`):

```bash
flatpak --user remote-add --if-not-exists flathub https://dl.flathub.org/repo/flathub.flatpakrepo
flatpak --user install -y flathub org.freedesktop.Platform//25.08 org.freedesktop.Sdk//25.08
```

3. Build and install the user Flatpak:

```bash
./scripts/build-flatpak.sh
# or without host flatpak-builder:
# flatpak --user install -y flathub org.flatpak.Builder
# ./scripts/build-flatpak.sh   # prefers host builder; see script for Builder fallback
flatpak run com.pvelo.Pvelo
```

Video codecs on 25.08 come from the runtime `codecs-extra` extension (installed with the
platform). Prefer `./scripts/vendor-ffmpeg.sh` before packaging if you want a bundled ffmpeg.
