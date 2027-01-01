#!/usr/bin/env bash
# Uso: scripts/prove-allineamento.sh   Copia le foto di testdata/ sull'emulatore, per i test di allineamento.
# Le foto restano sull'emulatore in /data/local/tmp/paintlapse-foto; con ANDROID_SERIAL si sceglie un altro dispositivo di sviluppo.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
export ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
DEST=/data/local/tmp/paintlapse-foto
adb shell mkdir -p "$DEST/quadro" "$DEST/altro" "$DEST/cavalletto" "$DEST/tagliata" "$DEST/ultime" "$DEST/maiale" "$DEST/gatto" "$DEST/cominciato"
adb push "$ROOT"/testdata/2026-12-22-notte/*.jpg "$DEST/quadro/" >/dev/null
adb push "$ROOT"/testdata/2026-12-22-altro-quadro/*.jpg "$DEST/altro/" >/dev/null
for d in cavalletto tagliata ultime; do adb push "$ROOT"/testdata/2026-12-27-pixel/$d/*.jpg "$DEST/$d/" >/dev/null; done
adb push "$ROOT"/testdata/2027-01-01-maiale/maiale/*.jpg "$DEST/maiale/" >/dev/null
adb push "$ROOT"/testdata/2027-01-01-lucilla/*.jpg "$DEST/gatto/" >/dev/null
adb push "$ROOT"/testdata/2027-01-01-pixel-avvisi/*.jpg "$DEST/cominciato/" >/dev/null
adb shell chmod -R a+rX "$DEST"
echo "foto copiate: $(adb shell ls "$DEST/quadro" "$DEST/altro" "$DEST/cavalletto" "$DEST/tagliata" "$DEST/ultime" "$DEST/maiale" "$DEST/gatto" "$DEST/cominciato" | grep -c jpg)"
