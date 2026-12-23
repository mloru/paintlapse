#!/usr/bin/env bash
# Uso: scripts/controlla-dex.sh [apk]   (default: APK release)
# Segnala classi la cui superclasse package-private sta in un altro pacchetto (crash a runtime: IllegalAccessError).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
APK="${1:-$(find "$ROOT/app/build/outputs/apk/release" -name '*.apk' 2>/dev/null | head -n1)}"
[ -f "$APK" ] || { echo "errore: APK non trovato (compila: scripts/verifica.sh assembleRelease -PconsentiUrlVuoto)"; exit 1; }
DX="$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -n1)dexdump"
D="$(mktemp -d)"; trap 'rm -rf "$D"' EXIT
unzip -q -o "$APK" 'classes*.dex' -d "$D"
for f in "$D"/*.dex; do "$DX" -l plain "$f" 2>/dev/null | grep -E "^  (Class descriptor|Access flags|Superclass)"; done > "$D/classes.txt" || true
if OUT="$(python3 -I "$(dirname "${BASH_SOURCE[0]}")/controlla-dex.py" "$D/classes.txt")"; then
  echo "dex OK"
else
  echo "$OUT" | grep INACCESSIBILE; exit 1
fi
