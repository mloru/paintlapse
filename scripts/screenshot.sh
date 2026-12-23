#!/usr/bin/env bash
# Uso: scripts/screenshot.sh NN nome   -> verifiche/NN/nome.png
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
[ $# -eq 2 ] || { echo "uso: screenshot.sh NN nome"; exit 2; }
mkdir -p "$ROOT/verifiche/$1"
adb exec-out screencap -p >"$ROOT/verifiche/$1/$2.png"
echo "$ROOT/verifiche/$1/$2.png"
