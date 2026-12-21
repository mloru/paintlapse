# Unità 09 — revisione

**Esito: approvata con correzioni** (1 importante, 6 minori). Revisore: Opus 5.5, effort `medium`.

Verifiche rifatte: `verifica.sh assembleDebug lint testDebugUnitTest connectedDebugAndroidTest` → OK, **53 test strumentati, 0 saltati**
(`ExposureLockerTest` 5/5: frontale `fonte STILL`, `ae=true awb=true`, ISO 100; tempo aggiunto in media 169 ms). Sorgenti di CameraX
1.7.0 letti dalla cache Gradle (`camera-camera2`, `camera-camera2-pipe`). Esperimento con un test temporaneo (poi cancellato), vedi punto 1.

## Risposte ai punti di attenzione
- **`applyCamera2Interop` unisce, non sostituisce.** Le opzioni stanno in un `MutableConfig` persistente
  (`Camera2CameraControlCompatImpl.configBuilder`): `setCaptureRequestOption`/`clearCaptureRequestOption` inseriscono e tolgono singole
  chiavi, e il callback ripetuto è un'opzione come le altre (`SESSION_REPEATING_CAPTURE_CALLBACK_OPTION`). La KDoc lo dice: «update
  parameters incrementally without clearing previously set keys». Le opzioni **sopravvivono all'unbind** (`Camera2CameraControl.reset()`:
  «will store the CaptureRequestOptions while use case is detached») e vengono riapplicate al bind successivo: l'azzeramento in `attach` è giustificato.
  Il future si completa solo quando arriva un risultato con le nuove opzioni.
- **Precapture e lock.** La frontale dell'emulatore ha il flash (`flash.info.available TRUE`), quindi `MAXIMIZE_QUALITY` passa da
  `aePreCaptureApplyCapture` (trigger di precapture AE); `Controller3A` accetta `AE_STATE_LOCKED` come stato di uscita e lo still riporta
  `AE_LOCK=true` + `LOCKED`. Il valore salvato viene davvero dal `TotalCaptureResult` dello scatto (`fonte STILL` nel log). Timeout, nessun lock e
  cancellazione: corretti. Uscita durante lo scatto: vedi punto 1.
- **R8.** Nel `mapping.txt` i due callback sono fusi in una classe (`ao0`, `$r8$classId`) con `onCaptureCompleted` conservato; DSL inline,
  `kotlinx-coroutines-guava` presenti; nell'interop nessuna reflection (le opzioni hanno come id stringhe e oggetti `CaptureRequest.Key`). Rischio basso,
  ma il ramo con blocco non è mai stato eseguito in release (punto 6).
- **Diagnostica**: log e riga in Aggiornamenti bastano a capire il ramo sull'A25 (le combinazioni «disponibile» + «nessun blocco» indicano
  un lock ignorato). È discreta: `bodySmall` in una schermata dove lei non va.

## Problemi
1. **Importante — `camera/ExposureLocker.kt:131-137`: `applyCamera2Interop` in `lock()` non ha un tempo massimo.** Se la camera si stacca
   durante la messa a fuoco (BACK, HOME che ferma il lifecycle, unbind), `UseCaseManager` mette `requestControl = null` e
   `Camera2CameraControlCompatImpl.applyAsync` lascia il segnale «pending» finché non torna una camera. **Provato**: frontale, unbind dopo 67 ms →
   fuoco «no» in 68 ms, poi `lock()` resta sospeso per più di 8 s e riparte solo al rebind (`prima dello scatto +8165 ms`, `confermato dall'anteprima=true`:
   il blocco viene applicato alla sessione nuova). Effetti: una coroutine zombie nello scope applicativo, che con BACK può restare appesa per sempre;
   dopo HOME e ritorno lo scatto parte da solo al rientro. Il codice viola la regola dichiarata in README e concetto: «ogni attesa ha un tempo massimo».
   *Correzione:* un unico `withTimeoutOrNull` su apply + attesa della conferma (o un timeout dedicato all'apply); dopo `focus()`, uscire se
   `camera !== cam` (c'è stato un `detach`). Test di regressione: lock in background, unbind dopo ~60 ms, `lock()` deve tornare entro ~3 s.
2. **Minore — commento `ExposureLocker.kt:135`, README («non verificato se serva davvero») e concetto `camera2-interop-e-3a.md`**: ora è verificato
   (vedi sopra). Ridichiarare il callback non fa danni; scrivere che le opzioni si sommano e sopravvivono all'unbind (è questo il motivo
   dell'azzeramento). Nel concetto `coroutine-e-cancellazione.md`: i future di CameraX sono `nonCancellationPropagating`. `await()` cancellato
   smette di aspettare, ma non ferma l'operazione della fotocamera.
3. **Minore — `ExposureLocker.kt:99` (`attach`) → `CameraDiagnosticsStore.update` usa `commit()` sul main thread** (`bindToCamera` gira in
   `LaunchedEffect`): fa una scrittura su disco sincrona a ogni bind. Usare `withContext(Dispatchers.IO)` attorno all'update.
4. **Minore — tempo prima di «Scatta»**: l'azzeramento al bind costa ~0,55 s sull'emulatore (log: opzioni 93 ms + fuoco 457 ms) a ogni apertura
   della schermata sulle camere con lock (Pixel, forse A25). Misurarlo sul Pixel. Se si nota, saltare `cancelFocusAndMetering` quando nessuno scatto
   è rimasto interrotto, con un flag a livello di processo.
5. **Minore — `androidTest/.../ExposureLockerTest.kt:144-147`**: ora si sa che l'HAL dell'emulatore riporta `LOCKED`. Aggiungere `assertEquals(ExposureLock(true, true), lock)`,
   che protegge da regressioni (oggi il test passa anche con `false/false`). Il test scrive nelle `SharedPreferences` vere dell'app: sul Pixel
   in debug, dopo i test, la riga in Aggiornamenti mostra la frontale. Basta saperlo.
6. **Minore — ramo con blocco mai eseguito in release.** Nella lista «Serve Mirko» del Pixel, aggiungere: uno scatto con `installa.sh release` e
   `fonte STILL` nel log. Strumento proposto: un'opzione di `emulatore.sh` che avvia l'AVD con `-camera-back emulated` (posteriore FULL con lock,
   da verificare), così il ramo con blocco si prova dall'app e in release anche sull'emulatore.
7. **Minore — `.idea/misc.xml`** (`default="true"`): modifica dell'IDE finita nel diff. Toglierla.

## Fuori dal diff
- `scripts/sessioni.sh` (merge `chore/strumenti-sessioni`): corretto. È solo lettura, limitato ai dispositivi di sviluppo, `run-as` verificato e `python3 -I`.
  La copia di db, `-wal` e `-shm` non è atomica: con l'app attiva può dare un'istantanea incoerente. Per la diagnostica è accettabile.
- BACKLOG: la nota sul telefono di lei è chiara e corretta.

## Esito delle correzioni
1. **Importante — corretto.** Un solo `withTimeoutOrNull(1,5 s)` su richiesta + conferma; dopo il fuoco, se `camera !== cam` `lock()` esce subito senza chiedere nulla. Test `unbind_durante_il_fuoco_…`: `lock()` termina in ~65 ms, il rientro azzera le opzioni, nessun blocco sulla sessione nuova, scatto successivo `true/true`; con il codice vecchio il test fallisce.
2. **Minore — corretto.** Commento, README e concetti riscritti (opzioni sommate e persistenti all'unbind; future di CameraX non cancellati dall'`await`).
3. **Minore — corretto.** La scrittura della diagnostica (in `attach` e `result`) passa da `withContext(Dispatchers.IO)`; tenuto `commit()`.
4. **Minore — misurato, non cambiato.** Release su emulatore con posteriore emulata: azzeramento al bind 147 + 473 ms ≈ 0,6 s. Da misurare sul Pixel (nota in README e BACKLOG); l'ottimizzazione resta proposta.
5. **Minore — corretto.** `assertEquals(ExposureLock(true, true), lock)` nel test frontale; la nota sulle `SharedPreferences` è nel README.
6. **Minore — fatto.** `scripts/emulatore.sh camera-emulata` (merge `chore/emulatore-camera-lock`): posteriore con lock dichiarato (verificato con `dumpsys media.camera`). Ramo con blocco provato in **release** sull'emulatore: `ae=true awb=true (fonte STILL) → ramo LOCKED`. Scatto in release sul Pixel aggiunto alla lista «Serve Mirko».
7. **Minore — corretto.** `.idea/misc.xml` ripristinato come in `develop`.
