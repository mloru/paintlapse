# Unità 09 — blocco AE/AWB con Camera2 interop, ramo registrato

## Cosa e perché
A ogni scatto l'app mette a fuoco, **blocca esposizione (AE) e bilanciamento del bianco (AWB)** se la fotocamera dichiara di poterlo
fare, scatta e sblocca. Nella `Session` finiscono `ae_locked`/`awb_locked` **confermati** dal risultato della fotocamera (richiesto
≠ ottenuto: [camera2-interop-e-3a.md](../../concetti/camera2-interop-e-3a.md)); `false/false` = ramo «normalizzazione della luce»
(arriva con la feature 2). Senza lock, o se la conferma non arriva entro i tempi massimi, si scatta lo stesso: nessun crash, nessuno
scatto perso per colpa del blocco. Il ramo si legge nel log `PaintLapseCamera`, in una riga in fondo a ⋮ → Aggiornamenti (anche
sull'A25 in release) e con `scripts/sessioni.sh`. **Schema Room invariato** (`controlla-schema.sh` OK), nessuna libreria nuova da
scaricare (`kotlinx-coroutines-guava` era già nel classpath: ora è dichiarata nel catalogo).
Nota per la feature 2 (il lock non rende confrontabili sessioni diverse) già in BACKLOG «Serve Mirko».

## Come rivederla
`git log --oneline develop..HEAD`, poi:
1. `photo/ExposureLockRules.kt` + `test/.../photo/ExposureLockRulesTest.kt`: la logica pura (`LockReading`, `chooseReading`, `branchOf`).
2. `photo/ShotExposure.kt` (interfaccia `lock/result/unlock`) e `photo/ShotSaver.kt` (`captureAndSave`: `safely`, sblocco in
   parallelo al salvataggio).
3. `camera/ExposureLocker.kt`: il glue Camera2 (`attach`, `lock`, `result`, `unlock`, callback, tempi massimi).
4. `ui/camera/CameraViewModel.kt` (`camera2Interop` sullo `ImageCapture.Builder`, `attach` dopo il bind, `detach` all'uscita).
5. `camera/CameraDiagnostics.kt` (store in `SharedPreferences`), `ui/update/CameraDiagnosticsText.kt` e la riga in `UpdateScreen`.
6. Test: `androidTest/.../camera/ExposureLockerTest.kt`, `photo/ShotSaverTest.kt` (due test nuovi), `CaptureTest.kt`.
7. `scripts/sessioni.sh` (già in `develop` con `chore/strumenti-sessioni`).

## Verifiche (emulatore API 36)
- `verifica.sh assembleDebug lint testDebugUnitTest connectedDebugAndroidTest`: OK, **53 test strumentati**, JVM OK, nessun avviso.
- **Ramo normalizzazione** (posteriore virtualscene, id 10, `LIMITED`, lock AE/AWB non dichiarati): test strumentato e app a mano:
  nessun `startFocusAndMetering`, sessione `ae=0 awb=0` (`sessioni.sh`), riga «blocco … non disponibile … nessun blocco, la luce
  andrà normalizzata» in Aggiornamenti (`verifiche/09/aggiornamenti-posteriore.png`).
- **Ramo con blocco** (frontale, id 1, `FULL`, lock dichiarato, regioni AWB = 0): `ExposureLockerTest` → fuoco ok in ~250 ms, richiesta
  e conferma dall'anteprima, poi dallo **scatto vero** (`fonte STILL`): `ae=true awb=true`, esposizione ~2,1 ms, ISO 100. Il registro
  coincide con la diagnostica; dopo lo scatto i fotogrammi tornano a `AE_LOCK=false`. **L'HAL finto riporta `LOCKED`**: il rischio
  del piano non si è verificato (resta da vedere se Pixel e A25 fanno lo stesso).
- **Fallback e cancellazioni**: `lock()` cancellato dopo 30 ms + `unlock()` → nessun blocco residuo e scatto successivo normale;
  locker non collegato → ogni passo ritorna senza errori; blocco che lancia (`ShotSaverTest`) → si scatta lo stesso e si sblocca;
  cattura che fallisce → `unlock` chiamato comunque. Camera frontale mai raggiungibile dall'app: solo da test strumentato.
- **Tempo di scatto** (frontale, scatti alternati con/senza blocco, media di 3): senza 857 ms, con **1042 ms → +182 ms** fino al
  risultato (fuoco ~250 ms + conferma, ma l'esposizione bloccata fa saltare il precapture di `MAXIMIZE_QUALITY`). Lo sblocco costa
  ~0,7 s sull'emulatore (opzioni + `cancelFocusAndMetering`) ma corre **in parallelo al salvataggio**. Posteriore: nessun ritardo
  (niente fuoco, niente lock, niente azzeramento al bind). Sul Pixel i numeri veri.
- **Scatto + BACK subito** (posteriore): `ERROR_CAMERA_CLOSED` come nell'unità 08, nessun crash, camera `libera` (`fotocamera.sh`),
  nessun file residuo. `ciclo-camera.sh`: tutti OK (rotazione, HOME, processo ucciso, BACK).
- **Release (R8)**: `assembleRelease`, `controlla-dex.sh` → `dex OK`, `installa.sh release`, un quadro e uno scatto: log
  `PaintLapseCamera` presente (R8 non lo toglie), riga in Aggiornamenti corretta. In release il ramo con blocco **non è
  provato** (serve la frontale o il Pixel).
- `sessioni.sh` provato su build debug (output sopra); su release esce con «run-as non disponibile», come `foto.sh`.

## Decisioni prese in autonomia
- **`ExposureLocker` nasce col ViewModel e si collega dopo il bind** (`attach(camera)`), invece di essere creato dopo il bind come
  scriveva il piano: il callback dello still va dato a `ImageCapture.Builder` prima del bind. Scartato: ricostruire l'`ImageCapture`.
- **`CameraDiagnosticsStore` creato nel passo 2**, non nel 4 come nel piano: il locker lo usa e ogni commit doveva compilare.
- **Nessun azzeramento al bind se la camera non dichiara lock**: non si è mai impostato nulla, e `cancelFocusAndMetering` costava
  ~0,5 s prima di poter toccare «Scatta». Per la stessa ragione il callback ripetuto lì non si registra.
- **Azzeramento e sblocco in due passi indipendenti, ciascuno con 1 s** (opzioni, poi fuoco): con un solo tempo da 1 s scadeva
  (0,1–0,3 s + 0,5 s) e il fuoco non veniva annullato.
- **Sblocco in parallelo al salvataggio** (`launch(NonCancellable)` in `ShotSaver`, atteso alla fine) invece che prima: toglie
  ~0,7 s dal tempo percepito. `lock()`/`result()`/`unlock()` sono avvolti in `safely`: un errore del blocco non perde lo scatto.
- `setRepeatingCaptureCallback`/`setStillCaptureCallback` a un argomento in Kotlin sono proprietà (`repeatingCaptureCallback = …`):
  l'overload a funzione non si risolve (vedi il concetto). Il callback ripetuto si ridichiara a ogni `apply` per prudenza
  (se `apply` sostituisse le opzioni invece di unirle); non verificato se serva davvero.
- Riga di diagnostica anche con gli aggiornamenti disattivati (build debug/staging senza URL); riusa `UpdateMessage` come
  «testo + argomenti».

## Da provare sul Pixel / A25 (con Mirko; già in «Serve Mirko»)
- Pixel: `adb logcat -s PaintLapseCamera` all'apertura (livello hardware, lock, regioni, capacità) e a ogni scatto (fuoco, `fonte
  STILL`/`PREVIEW`, ISO e tempo uguali tra due scatti ravvicinati); `sessioni.sh` → `ae=1 awb=1`; tempo aggiunto dal blocco (se oltre
  ~2,5 s ridurre `FOCUS_TIMEOUT_MS`); fuoco su tela poco contrastata.
- A25 all'installazione (release, il log non è tolto): caratteristiche nel log e riga in ⋮ → Aggiornamenti.

## Concetti
Nuovo: [camera2-interop-e-3a.md](../../concetti/camera2-interop-e-3a.md). Estesi: [camerax-e-lifecycle.md](../../concetti/camerax-e-lifecycle.md)
(interop V2, fuoco), [coroutine-e-cancellazione.md](../../concetti/coroutine-e-cancellazione.md) (`withTimeoutOrNull`, `await` su
`ListenableFuture`, `NonCancellable` con tempo massimo). Già presenti: [sharedpreferences.md](../../concetti/sharedpreferences.md),
[viewmodel-e-stateflow.md](../../concetti/viewmodel-e-stateflow.md), [strings-xml.md](../../concetti/strings-xml.md).
