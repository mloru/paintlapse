#!/usr/bin/env bash
# Uso: scripts/verifica.sh [task gradle...]   (default: assembleDebug lint testDebugUnitTest)
# Output minimo: "verifica OK" oppure le righe d'errore utili. Log: verifiche/gradle-ultimo.log
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_comune.sh"
cd "$ROOT"
TASKS=("$@"); [ $# -gt 0 ] || TASKS=(assembleDebug lint testDebugUnitTest)
mkdir -p verifiche
LOG=verifiche/gradle-ultimo.log
if ./gradlew -q --console=plain "${TASKS[@]}" >"$LOG" 2>&1; then
  echo "verifica OK: ${TASKS[*]}"; exit 0
fi
echo "verifica FALLITA: ${TASKS[*]}"
grep -n -E '^e: |error|FAILED|What went wrong|Lint found|Caused by' "$LOG" | head -n 40 || true
grep -A3 'What went wrong' "$LOG" | head -n 6 || true
grep -o -E '(file://)?[^ ]*reports/lint-results[^ ]*\.html' "$LOG" | head -n1 | sed 's/^/report lint: /' || true
echo "log completo: $ROOT/$LOG"
exit 1
