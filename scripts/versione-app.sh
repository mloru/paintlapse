#!/usr/bin/env bash
# Uso: scripts/versione-app.sh
# Una riga: versionCode, versionName, installer, appop REQUEST_INSTALL_PACKAGES dell'app installata.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
DUMP="$(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r')"
VC="$(sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' <<<"$DUMP" | head -n1)"
[ -n "$VC" ] || { echo "app non installata"; exit 1; }
VN="$(sed -n 's/.*versionName=\(.*\)/\1/p' <<<"$DUMP" | head -n1)"
INST="$(adb shell pm list packages -i "$PKG" 2>/dev/null | tr -d '\r' | grep "package:$PKG " | sed -n 's/.*installer=//p' | head -n1)"
OP="$(adb shell appops get "$PKG" REQUEST_INSTALL_PACKAGES 2>/dev/null | tr -d '\r' | head -n1)"
echo "versionCode=$VC versionName=$VN installer=${INST:-?} appop[REQUEST_INSTALL_PACKAGES]=${OP:-?}"
