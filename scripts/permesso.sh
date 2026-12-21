#!/usr/bin/env bash
# Uso: scripts/permesso.sh grant|revoke|reset|fisso|stato [permesso=CAMERA]
# reset = revoke + azzera i flag user-set/user-fixed (come mai richiesto); fisso = revoke + user-fixed
# (come "negato per sempre"); stato = riga di dumpsys con concessione e flag.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
A="${1:-}"; P="android.permission.${2:-CAMERA}"
case "$A" in grant|revoke|reset|fisso|stato) ;; *) echo "uso: permesso.sh grant|revoke|reset|fisso|stato [permesso=CAMERA]"; exit 2;; esac
[ "$A" = stato ] || solo_dispositivi_sviluppo "modificare i permessi (permesso.sh $A)"
adb shell pm list packages "$PKG" | grep -q "package:$PKG\$" || { echo "errore: $PKG non installato"; exit 1; }
run() { local o; o=$(adb shell "$@" 2>&1) || { echo "errore: $(echo "$o" | grep -v "^\s*at " | head -n 3)"; exit 1; }
  if [ -n "$o" ]; then echo "errore: $o"; exit 1; fi; }
case "$A" in
  grant)  run pm grant "$PKG" "$P" ;;
  revoke) run pm revoke "$PKG" "$P" ;;
  reset)  run pm revoke "$PKG" "$P"; run pm clear-permission-flags "$PKG" "$P" user-set user-fixed ;;
  fisso)  run pm revoke "$PKG" "$P"; run pm set-permission-flags "$PKG" "$P" user-fixed ;;
esac
R="$(adb shell dumpsys package "$PKG" | grep -E "^\s+$P: " | tail -n1 | sed 's/^ *//' || true)"
[ -n "$R" ] || { echo "errore: l'app non dichiara $P (o il nome è sbagliato)"; exit 1; }
echo "$R"
