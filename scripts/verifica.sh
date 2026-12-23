#!/usr/bin/env bash
# Uso: scripts/verifica.sh [task gradle...]   (default: assembleDebug lint testDebugUnitTest)
# Output minimo: "verifica OK" oppure le righe d'errore utili. Log: verifiche/gradle-ultimo.log
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
cd "$ROOT"
TASKS=("$@"); [ $# -gt 0 ] || TASKS=(assembleDebug lint testDebugUnitTest)
mkdir -p verifiche
LOG=verifiche/gradle-ultimo.log
# Test strumentati: la release installata ha un'altra firma e non è debuggable → i test girerebbero a vuoto. La disinstallo.
for t in "${TASKS[@]}"; do
  if [[ "$t" == *connected*AndroidTest ]]; then
    solo_dispositivi_sviluppo "eseguire i test strumentati ($t)"
    INFO="$(adb shell dumpsys package "$PKG" 2>/dev/null | grep -m1 'pkgFlags=' || true)"
    if [ -n "$INFO" ] && [[ "$INFO" != *DEBUGGABLE* ]]; then
      echo "app installata non debuggable (release): la disinstallo prima dei test (dati dell'emulatore persi)"
      solo_emulatore "disinstallare la release prima dei test strumentati"
      adb uninstall "$PKG" >/dev/null
    fi
    break
  fi
done
"$(dirname "${BASH_SOURCE[0]}")/controlla-schema.sh" || exit 1
if ./gradlew --console=plain "${TASKS[@]}" >"$LOG" 2>&1; then
  # Gradle (KSP) riscrive in silenzio gli schemi: ricontrollo dopo la build
  "$(dirname "${BASH_SOURCE[0]}")/controlla-schema.sh" || { echo "(schema cambiato dalla build)"; exit 1; }
  for t in "${TASKS[@]}"; do
    if [[ "$t" == *connected*AndroidTest ]]; then
      N=$(cat app/build/outputs/androidTest-results/connected/*/TEST-*.xml app/build/outputs/androidTest-results/connected/TEST-*.xml 2>/dev/null | grep -o -E '<testsuite [^>]*tests="[0-9]+"' | grep -o -E 'tests="[0-9]+"' | grep -o '[0-9]*' | paste -sd+ | bc 2>/dev/null || true)
      if [ -z "${N:-}" ] || [ "$N" -eq 0 ]; then
        echo "ERRORE: $t ha eseguito 0 test (controlla emulatore/filtri)"; exit 1
      fi
      echo "test strumentati eseguiti: $N"
    fi
  done
  W=$(grep -E '^w: ' "$LOG" | sort -u || true)
  if [ -n "$W" ]; then
    echo "avvisi compilatore Kotlin: $(echo "$W" | wc -l)"
    echo "$W" | head -n 20
  fi
  echo "verifica OK: ${TASKS[*]}"; exit 0
fi
echo "verifica FALLITA: ${TASKS[*]}"
grep -n -E '^e: |error|FAILED|What went wrong|Lint found|Caused by' "$LOG" | head -n 40 || true
grep -A3 'What went wrong' "$LOG" | head -n 6 || true
grep -o -E '(file://)?[^ ]*reports/lint-results[^ ]*\.html' "$LOG" | head -n1 | sed 's/^/report lint: /' || true
echo "log completo: $ROOT/$LOG"
exit 1
