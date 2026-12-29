#!/bin/sh
# Off-car tests: the plain Java part (core), then the real service against a pretend car (tools/preview/stubs/com/hkmc).
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd)
OUT=$ROOT/tests/out; rm -rf "$OUT"; mkdir -p "$OUT/files"
A=$ROOT/app/src/com/nemesis/dimwit
javac -encoding UTF-8 -nowarn -d "$OUT" $(find "$A/core" "$ROOT/tools/preview/stubs" "$ROOT/tests/java" -name '*.java') "$A/Keeper.java" "$A/Screen.java" "$A/Restore.java" "$A/Usb.java" "$A/Tint.java" "$A/Cameras.java" "$A/Keys.java" "$A/Slider.java" "$A/Finder.java" "$A/CarReply.java" 2>&1 | grep -v "^Picked up\|^Note" || true
RC=0
for t in CoreTest com.nemesis.dimwit.CarTest; do
  java -Djava.io.tmpdir="$OUT/files" -Djava.awt.headless=true -cp "$OUT" $t > "$OUT/log" 2>&1 || RC=1
  grep -v "^Picked up" "$OUT/log" || true
done
exit $RC
