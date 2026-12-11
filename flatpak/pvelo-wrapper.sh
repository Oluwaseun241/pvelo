#!/bin/sh
# Flatpak entrypoint — prefer extension ffmpeg, then vendored binary, then PATH.
set -eu
ROOT="/app/lib/pvelo"
export PATH="/app/bin:${PATH:-}"

if [ -x /app/lib/ffmpeg/ffmpeg ]; then
  export PVELO_FFMPEG="/app/lib/ffmpeg/ffmpeg"
  export PATH="/app/lib/ffmpeg:${PATH}"
elif [ -x "$ROOT/usr/bin/ffmpeg" ]; then
  export PVELO_FFMPEG="$ROOT/usr/bin/ffmpeg"
  export PATH="$ROOT/usr/bin:${PATH}"
elif [ -x "$ROOT/bin/ffmpeg" ]; then
  export PVELO_FFMPEG="$ROOT/bin/ffmpeg"
  export PATH="$ROOT/bin:${PATH}"
fi

# Payload may be a staged AppDir (usr/lib/pvelo) or a bare Compose distributable.
if [ -x "$ROOT/usr/bin/Pvelo" ]; then
  export PATH="$ROOT/usr/bin:${PATH}"
  if [ -d "$ROOT/usr/lib/pvelo/lib" ]; then
    export LD_LIBRARY_PATH="$ROOT/usr/lib/pvelo/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
  fi
  exec "$ROOT/usr/bin/Pvelo" "$@"
fi

if [ -x "$ROOT/bin/Pvelo" ]; then
  if [ -d "$ROOT/lib" ]; then
    export LD_LIBRARY_PATH="$ROOT/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
  fi
  exec "$ROOT/bin/Pvelo" "$@"
fi

echo "Pvelo payload missing under $ROOT" >&2
exit 1
