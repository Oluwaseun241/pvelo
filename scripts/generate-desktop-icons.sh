#!/usr/bin/env bash
# Rebuild Windows .ico and macOS .icns from branding/pvelo-logo.png.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$ROOT/branding/pvelo-logo.png"
OUT="$ROOT/desktopApp/icons"

if [[ ! -f "$SRC" ]]; then
  echo "Missing $SRC" >&2
  exit 1
fi
if ! command -v magick >/dev/null 2>&1; then
  echo "ImageMagick (magick) is required to generate desktop icons." >&2
  exit 1
fi

mkdir -p "$OUT"

magick "$SRC" -background none \
  -define icon:auto-resize=256,128,64,48,32,16 \
  "$OUT/pvelo.ico"

python3 - "$SRC" "$OUT/pvelo.icns" <<'PY'
import struct
import subprocess
import sys
import tempfile
from pathlib import Path

src = Path(sys.argv[1])
out = Path(sys.argv[2])
sizes = [
    (b"icp4", 16),
    (b"icp5", 32),
    (b"icp6", 64),
    (b"ic07", 128),
    (b"ic08", 256),
    (b"ic09", 512),
    (b"ic10", 1024),
    (b"ic11", 32),
    (b"ic12", 64),
    (b"ic13", 256),
    (b"ic14", 512),
]

chunks = []
with tempfile.TemporaryDirectory() as tmp:
    tmp_path = Path(tmp)
    for ostype, size in sizes:
        png_path = tmp_path / f"{ostype.decode()}-{size}.png"
        subprocess.check_call(
            [
                "magick",
                str(src),
                "-background",
                "none",
                "-resize",
                f"{size}x{size}",
                str(png_path),
            ]
        )
        data = png_path.read_bytes()
        if data[:8] != b"\x89PNG\r\n\x1a\n":
            raise SystemExit(f"expected PNG for {ostype!r}")
        chunks.append(ostype + struct.pack(">I", 8 + len(data)) + data)

body = b"".join(chunks)
out.write_bytes(b"icns" + struct.pack(">I", 8 + len(body)) + body)
print(f"wrote {out}")
PY

echo "Wrote $OUT/pvelo.ico and $OUT/pvelo.icns"
