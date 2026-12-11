# Flatpak

1. Build an AppImage (optionally vendor ffmpeg first):

```bash
./scripts/vendor-ffmpeg.sh   # optional
./scripts/build-appimage.sh
```

2. Build and install the user Flatpak:

```bash
./scripts/build-flatpak.sh
flatpak run com.pvelo.Pvelo
```

For host-quality codecs without a vendored binary:

```bash
flatpak install org.freedesktop.Platform.ffmpeg-full//24.08
```
