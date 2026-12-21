#!/usr/bin/env bash
# Uso: scripts/scrivi.sh "testo"
# Scrive il testo nel campo col fuoco (adb shell input text): spazi → %s, caratteri speciali protetti.
# Solo ASCII: accenti e simboli non ASCII (e '%') non passano da `input text`; lo script si ferma e avvisa.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
[ $# -eq 1 ] || { echo "uso: scrivi.sh \"testo\""; exit 2; }
solo_dispositivi_sviluppo "scrivere testo nell'app"
arg=$(python3 -I -c '
import sys
t = sys.argv[1]
if not t.isascii() or "%" in t or any(ord(c) < 32 for c in t):
    sys.exit(3)
t = t.replace(" ", "%s").replace("\x27", "\x27\\\x27\x27")
print("\x27" + t + "\x27")
' "$1") || { echo "errore: il testo contiene caratteri non ASCII, '%' o di controllo: input text non li supporta"; exit 3; }
adb shell "input text $arg"
echo "scritto: $1"
