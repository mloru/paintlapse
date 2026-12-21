# Unità 09 — blocco AE/AWB con Camera2 interop, ramo registrato

## Obiettivo
A ogni scatto, se la fotocamera dichiara `CONTROL_AE_LOCK_AVAILABLE`/`CONTROL_AWB_LOCK_AVAILABLE`, si mette a fuoco, si
bloccano esposizione e bilanciamento del bianco e si scatta. Nella `Session` si salva il blocco **confermato** dal
`CaptureResult` (`ae_locked`/`awb_locked`; `false` = ramo «normalizzazione», che arriva con la feature 2). Senza lock o senza
conferma entro un timeout si scatta lo stesso: mai un crash, mai uno scatto perso per colpa del blocco. Il ramo si legge nel log
`PaintLapseCamera`, in una riga della schermata Aggiornamenti (anche sull'A25 in release) e con `scripts/sessioni.sh`.
Nessuna libreria nuova da scaricare, schema Room invariato.

## Decisioni
- **API: Camera2 interop V2 di CameraX 1.7.0** (stabile, senza opt-in; ultima stabile, 18/11/2026): `cameraInfo.cameraCharacteristics`,
  `cameraControl.applyCamera2Interop { setCaptureRequestOption(CONTROL_AE_LOCK, true) … setRepeatingCaptureCallback(…) }`,
  `ImageCapture.Builder().camera2Interop { setStillCaptureCallback(…) }`. Scartate `Camera2CameraInfo`/`Camera2CameraControl`/
  `Camera2Interop.Extender` (deprecate in 1.7.0, `@ExperimentalCamera2Interop`). In 1.7.0 `camera-camera2` gira su CameraPipe.
- **Lock con `CONTROL_AE_LOCK`/`CONTROL_AWB_LOCK` via interop**, non con `FocusMeteringAction.setLockingMode(FLAG_AE|FLAG_AWB)` (nuovo
  in 1.7.0): quello blocca solo i 3A che hanno una regione di misura supportata, e molti telefoni (Samsung compresi; anche la camera
  frontale dell'emulatore: `maxRegions` AWB = 0) non hanno regioni AWB. Così AE/AWB misurano tutta l'inquadratura (la tela), non un
  riquadro centrale che cambia colore da una sessione all'altra.
- **Quando: al tocco di «Scatta», non al bind.** Sequenza: `startFocusAndMetering` al centro (`SurfaceOrientedMeteringPointFactory(1f,1f)`,
  solo `FLAG_AF`, `disableAutoCancel`, timeout 2 s) → lock AE/AWB (solo quelli disponibili) → attesa di `CONTROL_AE_STATE_LOCKED`/
  `AWB_STATE_LOCKED` nel callback ripetuto (timeout 1 s) → `takePicture` → sblocco nel `finally` (`clearCaptureRequestOption` +
  `cancelFocusAndMetering`, `NonCancellable`, errori ignorati). Scartato «lock al bind per tutta la schermata»: misurerebbe ciò che
  inquadra mentre alza il telefono (pavimento, tavolo) e la schermata fa comunque un solo scatto. Costo: +0,3–1 s allo scatto, misurato e
  loggato. Se nessun lock è disponibile niente messa a fuoco: comportamento identico all'unità 08.
- **Dopo ogni bind: azzeramento**, non ri-blocco (nota 09 del backlog reinterpretata): il controllo della camera vive quanto il
  processo, quindi dopo il bind si tolgono opzioni e metering rimasti da uno scatto interrotto, e si registra il callback ripetuto.
- **Cosa registrare: il confermato, dal risultato dello scatto stesso.** `ae = richiesta CONTROL_AE_LOCK == true && CONTROL_AE_STATE ==
  LOCKED` (idem AWB) letto nel `TotalCaptureResult` dello still (callback `setStillCaptureCallback`, attesa max 500 ms dopo
  `takePicture`); se lo still callback non arriva, si usa l'ultima conferma dell'anteprima prima dello scatto (log «conferma
  dall'anteprima»). Così si sa anche se `MAXIMIZE_QUALITY` rispetta il lock (la doc Camera2: con AE bloccata il precapture non cambia
  tempo e ISO). Scartato «richiesto» (sull'A25 non si potrebbe distinguere un lock ignorato).
- **Logica separata da Camera2** in `photo/ExposureLockRules.kt` (funzioni pure su `Boolean?`/`Int?`, costanti `CaptureResult.*_STATE_LOCKED`
  inlineate dal compilatore): supporto da caratteristiche nulle, cosa richiedere, conferma, scelta della fonte (still/anteprima), testo del
  ramo. Test JVM.
- **Glue Camera2 in `camera/ExposureLocker.kt`**, creato dal `CameraViewModel` dopo il bind con il `Camera` restituito; `ShotSaver.captureAndSave`
  riceve un'interfaccia `ShotExposure` (`lock()`, `result()`, `unlock()`; `NoExposureLock` per i test) al posto del valore fisso. Il lavoro resta
  nello scope applicativo (unità 08): BACK durante la messa a fuoco → `ERROR_CAMERA_CLOSED` come oggi.
- **`ListenableFuture.await()` da `kotlinx-coroutines-guava` 1.9.0**, già nel classpath in modo transitivo: si dichiara nel catalogo con
  `version.ref = kotlinxCoroutines`. Scartato `concurrent-futures-ktx` (non cancella il future se la coroutine viene cancellata).
- **Diagnostica**: al bind, log `PaintLapseCamera` con id, livello hardware, lock disponibili, modi AF, `maxRegions` AE/AWB/AF, capacità
  (`MANUAL_SENSOR`…), pixel array e risoluzioni; a ogni scatto: esito fuoco (ms), lock richiesti/confermati (anteprima e still), tempo
  di esposizione, ISO, tempo aggiunto. `CameraDiagnosticsStore` (SharedPreferences `camera_diagnostica`, `commit()`): livello, lock
  disponibili, ramo dell'ultimo scatto e data. Una riga `bodySmall` in fondo alla schermata Aggiornamenti (⋮, lei non ci va: non è
  invadente). Scartata una schermata «Informazioni» nuova (navigazione in più per una riga).
- **Normalizzazione Lab (punto 4): fuori da 1.0**, serve la tela ritagliata (feature 2). Qui solo il ramo.

## Passi (un commit ciascuno)
1. `photo/ExposureLockRules.kt` + `test/.../photo/ExposureLockRulesTest.kt`; catalogo e `build.gradle.kts` (coroutines-guava).
2. `camera/ExposureLocker.kt` (caratteristiche, log, reset, lock/attesa/sblocco, callback still e ripetuto) e `ShotExposure` in `ShotSaver`.
3. `CameraViewModel`: `camera2Interop` sullo `ImageCapture.Builder`, `ExposureLocker` dopo il bind (reset + log), passato allo scatto;
   `exposureLock` fisso rimosso. Test strumentato `camera/ExposureLockerTest` (frontale e posteriore dell'emulatore).
4. `camera/CameraDiagnostics.kt` (store + testo), `AppContainer`, riga in `UpdateScreen`/`UpdateViewModel`, `strings.xml`; test JVM del testo.
5. `scripts/sessioni.sh` + `scripts/README.md`.
6. README dell'unità e concetto nuovo.

## File toccati
Nuovi: `photo/ExposureLockRules.kt`, `camera/ExposureLocker.kt`, `camera/CameraDiagnostics.kt`, `test/.../photo/ExposureLockRulesTest.kt`,
`test/.../camera/CameraDiagnosticsTest.kt`, `androidTest/.../camera/ExposureLockerTest.kt`, `scripts/sessioni.sh`. Modificati:
`gradle/libs.versions.toml`, `app/build.gradle.kts`, `photo/ShotSaver.kt`, `photo/ExposureLock.kt` (KDoc), `ui/camera/CameraViewModel.kt`,
`AppContainer.kt`, `ui/update/UpdateScreen.kt`, `UpdateViewModel.kt`, `res/values/strings.xml`, `CaptureTest.kt`, `scripts/README.md`.

## Verifica
- Emulatore (già visto con `dumpsys media.camera`): **posteriore virtualscene** id 10, `LIMITED`, AE/AWB lock **FALSE**, AF `[OFF, AUTO]`
  → ramo normalizzazione; **frontale** id 1, `FULL`, AE/AWB lock **TRUE**, `maxRegions [1 0 1]` → ramo lock.
- `verifica.sh assembleDebug lint testDebugUnitTest connectedDebugAndroidTest`. `ExposureLockerTest`: frontale → lock confermati
  (se l'HAL finto non riporta `LOCKED`: annotare e verificare almeno richiesta inviata e nessun crash); posteriore → `false/false`, nessun
  `startFocusAndMetering`; timeout rispettati. `CaptureTest`: sessione `false/false`, riga diagnostica salvata.
- A mano (debug): `logcat -s PaintLapseCamera` al bind e allo scatto; `sessioni.sh` → `ae=0 awb=0`; screenshot della riga in Aggiornamenti
  (`verifiche/09/`); `ciclo-camera.sh` OK; scatto + BACK subito → nessun crash, camera `libera`; dopo HOME e ritorno il reset al bind è nel log.
- Release: `assembleRelease`, `controlla-dex.sh`, `installa.sh release`, uno scatto, log senza crash.
- Pixel (con Mirko): caratteristiche nel log, `sessioni.sh` → `1/1`, tempo aggiunto, ISO/tempo uguali tra due scatti ravvicinati.
  A25 (all'installazione, `adb logcat -s PaintLapseCamera`, il log non è tolto da R8): caratteristiche e riga in Aggiornamenti.

## Rischi
- **Il lock non rende confrontabili sessioni diverse**: vale solo dentro lo scatto (la misura si rifà ogni volta, sulla tela sempre più
  colorata e con luce diversa). Per la feature 2: probabilmente normalizzare sempre e usare `ae/awb_locked` solo come diagnostica
  (`Session.needsLightNormalization` andrà rivisto). Da segnalare a Mirko.
- `applyCamera2Interop` potrebbe sostituire invece di unire le opzioni: verificare che il callback ripetuto resti dopo il lock.
- Lo still callback potrebbe non arrivare con CameraPipe o arrivare dopo il file: ripiego sulla conferma dell'anteprima (loggato).
- L'HAL finto della frontale potrebbe non riportare `LOCKED`: il ramo lock si prova davvero solo sul Pixel.
- AF fallito (tela poco contrastata) o timeout: si blocca e si scatta lo stesso, con log.
- Tempo di scatto più lungo a mano libera: se sul Pixel supera ~2,5 s, ridurre il timeout del fuoco.

## Concetti per il README
Nuovo: `camera2-interop-e-3a.md` (3A, `CaptureRequest`→`CaptureResult` come richiesta/risposta, stati AE/AWB, richiesto ≠ ottenuto,
lock; paragone PHP: chiamata a un'API esterna di cui si controlla la risposta, non solo il 200). Da estendere: `camerax-e-lifecycle.md`
(interop V2, focus e metering), `coroutine-e-cancellazione.md` (`withTimeoutOrNull`, `await` sui `ListenableFuture`). Già presenti:
`sharedpreferences.md`, `viewmodel-e-stateflow.md`, `test-strumentati-compose.md`, `strings-xml.md`, `gradle-e-version-catalog.md`.

## Strumenti proposti
- `scripts/sessioni.sh [paintingId]` (solo build debug, solo dispositivi di sviluppo): copia `databases/paintlapse.db` con `-wal` e `-shm`
  via `run-as … cat` in `verifiche/db/`, e con `python3 -I` + `sqlite3` stampa id, quadro, data, `ae_locked`, `awb_locked`, path.
  Niente `sqlite3` sul telefono (sul Pixel di serie non c'è).
