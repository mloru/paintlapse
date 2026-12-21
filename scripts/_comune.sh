# Funzioni comuni (da includere con source). Non eseguire direttamente.
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
PKG=it.mirkolorusso.paintlapse

# --- Sicurezza dispositivo ---------------------------------------------------
# Con più dispositivi collegati usa l'emulatore (ANDROID_SERIAL); se non c'è, si ferma.
seleziona_dispositivo() {
  [ -z "${ANDROID_SERIAL:-}" ] || return 0
  local lista n emu
  lista="$(adb devices 2>/dev/null | awk '$2=="device" {print $1}')"
  n="$(printf '%s\n' "$lista" | grep -c . || true)"
  [ "$n" -gt 1 ] || return 0
  emu="$(printf '%s\n' "$lista" | grep -m1 '^emulator-' || true)"
  if [ -z "$emu" ]; then
    echo "errore: più dispositivi collegati e nessun emulatore. Scollega i telefoni o imposta ANDROID_SERIAL." >&2
    exit 1
  fi
  export ANDROID_SERIAL="$emu"
}
seleziona_dispositivo

# True se il dispositivo target è un emulatore.
e_emulatore() {
  local s
  s="$(adb get-serialno 2>/dev/null | tr -d '\r')"
  [[ "$s" == emulator-* ]] && return 0
  [ "$(adb shell getprop ro.kernel.qemu 2>/dev/null | tr -d '\r')" = 1 ]
}

# Da chiamare prima di ogni operazione distruttiva (uninstall, pm clear): rifiuta se non è un emulatore.
# $1 = descrizione dell'operazione.
solo_emulatore() {
  e_emulatore && return 0
  echo "RIFIUTATO: «${1:-operazione distruttiva}» cancellerebbe i dati dell'app, e il dispositivo collegato non è un emulatore." >&2
  echo "Se è il telefono di lei: non toccarlo con gli script. A mano, solo se serve davvero: 'adb install -r' mantiene i dati;" >&2
  echo "se la firma è diversa l'installazione fallisce e disinstallare significa perdere i quadri (esporta prima, o usa l'emulatore)." >&2
  exit 3
}

# Da chiamare prima di ogni operazione che installa o modifica lo stato dell'app/del dispositivo:
# consentita solo su emulatore o su un seriale elencato in scripts/dispositivi-sviluppo.txt (locale, fuori da git).
# $1 = descrizione dell'operazione.
solo_dispositivi_sviluppo() {
  e_emulatore && return 0
  local s f="$ROOT/scripts/dispositivi-sviluppo.txt"
  s="$(adb get-serialno 2>/dev/null | tr -d '\r')"
  if [ -n "$s" ] && [ -f "$f" ] && grep -v '^[[:space:]]*#' "$f" | tr -d '\r' | awk '{print $1}' | grep -qxF "$s"; then
    return 0
  fi
  echo "RIFIUTATO: «${1:-operazione}» su '${s:-nessun dispositivo}': non è un emulatore né un dispositivo di sviluppo." >&2
  echo "Se è il Pixel di sviluppo: aggiungi il seriale (da 'adb devices') in scripts/dispositivi-sviluppo.txt, una riga per seriale" >&2
  echo "(modello: scripts/dispositivi-sviluppo.txt.esempio). Se è il telefono di lei: non toccarlo con gli script." >&2
  exit 4
}

# Avvia l'app come dal launcher (niente seconda MainActivity nel task).
avvia_app() {
  adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$PKG/.MainActivity" 2>&1
}
