#!/bin/sh
# Draws the screen off-car into PNGs and checks it. Usage: tools/preview/run.sh [out dir]   (Roboto should be installed)
set -e
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
OUT=${1:-$ROOT/build/preview}; B=$ROOT/build/preview-classes; rm -rf "$B"; mkdir -p "$B/files"
A=$ROOT/app/src/com/nemesis/dimwit
javac -encoding UTF-8 -nowarn -d "$B" $(find "$A/core" "$ROOT/tools/preview" -name '*.java') "$A/Panel.java" "$A/Keeper.java" "$A/Screen.java" "$A/Restore.java" "$A/Usb.java" "$A/Tint.java" "$A/Cameras.java" "$A/Keys.java" "$A/Slider.java" "$A/Finder.java" "$A/CarReply.java" 2>&1 | grep -v "^Picked up\|^Note" || true
RC=0
java -Djava.io.tmpdir="$B/files" -Djava.awt.headless=true -cp "$B" com.nemesis.dimwit.Preview "$OUT" > "$B/log" 2>&1 || RC=1
grep -v "^Picked up" "$B/log" || true
exit $RC
