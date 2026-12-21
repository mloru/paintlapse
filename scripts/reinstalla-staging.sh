#!/usr/bin/env bash
# Uso: scripts/reinstalla-staging.sh [N] [allow|default|ignore]     (solo dispositivi di sviluppo)
# Riporta l'app allo stato "appena installata con adb": compila staging con versionCode N (default 1),
# force-stop, installa (senza avviare), imposta l'appop REQUEST_INSTALL_PACKAGES (default allow; "default" lo
# azzera = permesso non concesso), stampa la versione. Se il versionCode scende disinstalla (solo emulatore).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
N="${1:-1}"; OP="${2:-allow}"
[[ "$N" =~ ^[0-9]+$ ]] || { sed -n '2,5p' "$0"; exit 2; }
case "$OP" in allow|default|ignore) ;; *) sed -n '2,5p' "$0"; exit 2 ;; esac
solo_dispositivi_sviluppo "reinstallare la build staging $N"
"$ROOT/scripts/verifica.sh" assembleStaging "-PversionCode=$N" "-PversionName=1.0-staging$N" | tail -n 3
adb shell am force-stop "$PKG"
"$ROOT/scripts/installa.sh" staging --senza-avvio
adb shell appops set "$PKG" REQUEST_INSTALL_PACKAGES "$OP"
"$ROOT/scripts/versione-app.sh"
