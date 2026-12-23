#!/usr/bin/env bash
# Uso: scripts/ruota.sh 0|1   (0 = verticale, 1 = orizzontale). Disattiva la rotazione automatica.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
case "${1:-}" in 0|1) ;; *) echo "uso: ruota.sh 0|1"; exit 2;; esac
solo_dispositivi_sviluppo "cambiare la rotazione dello schermo"
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation "$1"
echo "user_rotation=$1 (rotazione automatica off)"
