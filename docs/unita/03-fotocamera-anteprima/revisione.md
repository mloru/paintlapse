# Unità 03 — revisione (Opus 5.5, contesto pulito)

**Esito: approvata con correzioni** (1 e 2 prima del merge; il resto può seguire).

## Verifiche rieseguite (emulatore API 36)
- `verifica.sh` OK; `verifica.sh connectedDebugAndroidTest` OK, 5 test.
- `fotocamera.sh`: anteprima → `in uso`; rotazione 1/0 → resta `in uso`, anteprima 4:3 intera; BACK → `libera`;
  HOME → `libera`, al ritorno `in uso`; morte del processo + rilancio → torna sullo scatto, `in uso`.
- Corse: rotazione subito dopo il tap (provider a freddo), tre rotazioni di fila, tap+BACK a 50/200/400 ms,
  BACK+tap durante l'animazione (il tap viene ignorato): nessun crash, nessun `already bound`, camera sempre coerente.
- Permesso: dialogo → rifiuto → "Riprova" → rifiuto → negato per sempre → "Apri impostazioni" → grant + BACK →
  anteprima. La rotazione con il messaggio "negato" non ripete il dialogo.
- Ciclo di vita, analisi: il `LocalLifecycleOwner` è quello della voce (Nav3 1.2.2 applica sempre
  `BackStackAwareLifecycleNavEntryDecorator`: RESUMED in cima, CREATED appena tolta, DESTROYED quando esce dalla
  composizione). In rotazione l'ON_DESTROY del vecchio owner fa sganciare a CameraX i use case prima del nuovo
  bind, quindi niente doppio binding; `awaitInstance` è sicuro da cancellare (CameraX usa `nonCancellationPropagating`).
  La divergenza `withContext(NonCancellable + Main.immediate)` è corretta e documentata.

## Problemi
1. **Importante** — `res/values/strings.xml:10` (+ `CameraPermission.kt:84-91`). Se alla prima richiesta lei chiude
   il dialogo senza scegliere (BACK o tocco fuori), `shouldShowRequestPermissionRationale` è `false` e compare
   "è stato negato e Android non lo chiede più": falso (riprodotto: flag del permesso vuoti, "Riprova" riapre il
   dialogo). Per un'utente non tecnica è un messaggio sbagliato e allarmante. Correzione minima: testo che regge
   entrambi i casi, ad es. "La fotocamera non è autorizzata. Tocca Riprova; se Android non mostra la richiesta,
   attivala dalle impostazioni: Autorizzazioni, poi Fotocamera." (il codice può restare com'è).
2. **Importante** (merge da `chore/strumenti-fotocamera`) — `scripts/verifica.sh:10-17`. Disinstalla senza chiedere
   qualunque build non debuggable sul dispositivo collegato. Con il telefono di lei collegato (prima installazione,
   aggiornamenti via adb) i suoi dati andrebbero persi: proprio ciò che CLAUDE.md vuole evitare. Il messaggio dice
   "dati dell'emulatore" ma il controllo non lo verifica. Correzione: disinstallare solo se
   `getprop ro.kernel.qemu` = 1 (o seriale `emulator-*`), altrimenti uscire con errore e spiegazione.
   Stesso rischio in `installa.sh:12` (firma diversa → uninstall), fuori dal diff.
3. **Minore** — `CameraViewModel.kt:52-55`. `bindToLifecycle` lancia `IllegalArgumentException` anche per
   combinazioni di use case non supportate (possibile dall'unità 08 con `ImageCapture`), che verrebbero mostrate come
   "non ha una fotocamera posteriore". Aggiungere almeno `Log.w(TAG, "bind fallito", e)`: sull'A25 non si potrà provare
   prima, e il log è l'unica traccia.
4. **Minore** — `docs/concetti/camerax-e-lifecycle.md:14`. "BACK non ferma l'Activity: per questo si fa unbind" è
   impreciso: l'owner è quello della voce di Nav3, che al BACK scende a CREATED (CameraX chiude già la camera) e poi
   a DESTROYED. L'`unbind` resta giusto (pulizia esplicita, azzera `surfaceRequest`), ma la motivazione va corretta.
5. **Minore** — `CameraPermission.kt:51,81`. `CameraPermission` non stabile e lambda nuova a ogni ricomposizione:
   ricompone `CameraPermissionMessage` inutilmente. Irrilevante oggi; volendo, `remember(launcher)` sulla lambda.

## Pronto per le unità 08–09
Sì, senza riscritture: `ImageCapture` si aggiunge nel ViewModel con `CAMERA_RESOLUTION` e va passato a
`bindToLifecycle` e a `unbind`. Per la 09 serviranno: tenere il `Camera` restituito da `bindToLifecycle` (oggi
scartato, riga 51) per `Camera2CameraInfo` (`CONTROL_AE/AWB_LOCK_AVAILABLE`) e `CameraControl`; e **riapplicare il
blocco AE/AWB dopo ogni bind**, perché la rotazione fa unbind + bind (decidere lì se bloccare l'orientamento in scatto).

## Fuori dal diff
- **Minore, strumenti** — `installa.sh:17` e `riavvia-processo.sh:18` avviano con `am start -n` (senza
  MAIN/LAUNCHER): se il task è nato dal launcher (o viceversa) Android impila una **seconda** `MainActivity`, che
  riparte dalla lista. Riprodotto: dopo `riavvia-processo.sh` due `Hist` nel task e "libera" invece di "in uso".
  Usare `am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n …` in entrambi. Da ricordare
  anche per la feature 0 (riavvio dopo l'aggiornamento).
- `fotocamera.sh` legge campi a posizione fissa di `dumpsys media.camera`: da riprovare sul Pixel (Android 17).

## Esito delle correzioni
1. Corretto: testo "La fotocamera non è autorizzata. Tocca Riprova; se Android non mostra la richiesta, attivala dalle impostazioni: Autorizzazioni, poi Fotocamera." (vero sia dopo chiusura del dialogo sia dopo negazione definitiva).
2. Risolto dal branch `fix/strumenti-sicurezza` (`solo_emulatore` in `_comune.sh`, usata da `verifica.sh` e `installa.sh`; più dispositivi → si usa l'emulatore), già in `develop` e unito qui.
3. Corretto: `Log.w(TAG, "bind fallito", e)` nel catch di `bindToLifecycle`.
4. Corretto: `docs/concetti/camerax-e-lifecycle.md` ora spiega che l'owner è la voce di Nav3 (BACK → CREATED → DESTROYED) e che l'`unbind` è pulizia esplicita.
5. Corretto: lambda `request` in `remember(launcher)`.
Fuori dal diff: avvio con MAIN/LAUNCHER e `ciclo-camera.sh` fatti in `fix/strumenti-sicurezza` (ciclo OK sull'emulatore anche dopo le correzioni); nota per la 09 aggiunta al BACKLOG.
