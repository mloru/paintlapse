# Camera2 interop e i 3A (esposizione, bianco, fuoco)

CameraX nasconde Camera2, ma per bloccare esposizione e bilanciamento del bianco bisogna scendere a Camera2 con l'**interop**.

## I 3A
La fotocamera regola da sola tre cose: **AF** (fuoco), **AE** (esposizione: tempo e ISO), **AWB** (bilanciamento del bianco).
Foto della stessa tela con luce che cambia = colori e luminosità che «ballano» tra una sessione e l'altra. Il **lock** congela AE/AWB
al valore misurato in quel momento, finché non lo si toglie.

## Richiesta e risposta
Camera2 ragiona così: per ogni fotogramma si manda una `CaptureRequest` (cosa voglio, es. `CONTROL_AE_LOCK = true`) e si riceve un
`CaptureResult` (cosa è successo: `CONTROL_AE_STATE`, `SENSOR_EXPOSURE_TIME`, `SENSOR_SENSITIVITY`…). Paragone PHP: una chiamata a
un'API esterna di cui **si legge il corpo della risposta**, non solo il 200.
**Richiesto ≠ ottenuto**: un HAL può ignorare il lock. Per questo `LockReading` (in `photo/ExposureLockRules.kt`) conta il blocco
solo se la richiesta aveva `AE_LOCK=true` **e** lo stato è `CONTROL_AE_STATE_LOCKED`; nella `Session` finisce solo il confermato.

## Cosa dichiara la fotocamera
`CameraCharacteristics` (descrizione fissa, come la scheda tecnica): `CONTROL_AE_LOCK_AVAILABLE`, `CONTROL_AWB_LOCK_AVAILABLE`,
`CONTROL_AF_AVAILABLE_MODES`, `CONTROL_MAX_REGIONS_*` (quante zone di misura accetta ciascun 3A), livello hardware
(`LEGACY < LIMITED < FULL < LEVEL_3`). Sull'emulatore: posteriore (virtualscene, id 10) `LIMITED`, niente lock → ramo normalizzazione;
frontale (id 1) `FULL`, lock AE e AWB, ma **0 regioni AWB** (per questo non si usa `FocusMeteringAction.setLockingMode`).

## Interop V2 (CameraX 1.7)
- `camera.cameraInfo.cameraCharacteristics` → le caratteristiche.
- `camera.cameraControl.applyCamera2Interop { setCaptureRequestOption(KEY, valore); clearCaptureRequestOption(KEY); repeatingCaptureCallback = cb }`
  (suspend): le opzioni vengono **aggiunte** (non sostituiscono le altre) a **tutte** le richieste, anteprima e scatto, e
  **sopravvivono all'unbind**: al bind successivo vengono riapplicate. Per questo `attach` le azzera a ogni bind. Il future si
  completa solo quando arriva un risultato con le nuove opzioni: **senza camera collegata resta sospeso** finché non ne torna una.
- `ImageCapture.Builder().camera2Interop { stillCaptureCallback = cb }`: il callback riceve il risultato dello scatto vero.
  Va dato al builder **prima** del bind: per questo `ExposureLocker` nasce col ViewModel e si collega alla camera dopo (`attach`).
- Nel lambda `setRepeatingCaptureCallback(x)` in Kotlin è la **proprietà** `repeatingCaptureCallback = x` (l'overload a un argomento
  non si risolve come funzione). Le vecchie `Camera2CameraControl`/`Camera2Interop.Extender` sono deprecate.

## Il ciclo dello scatto (`ExposureLocker`)
fuoco al centro (`startFocusAndMetering`, solo AF, max 2 s) → `AE_LOCK`/`AWB_LOCK` → attesa dello stato `LOCKED` nel callback ripetuto
(un solo tempo massimo di 1,5 s su richiesta + conferma; se dopo il fuoco la camera si è staccata, `lock()` esce subito) → scatto → lettura del risultato dello still (max 0,5 s, altrimenti l'ultima conferma dell'anteprima) → sblocco
(`clearCaptureRequestOption` + `cancelFocusAndMetering`). Ogni attesa ha un tempo massimo: si scatta comunque.
Il lock vale **dentro lo scatto**, non tra sessioni diverse (la misura si rifà ogni volta): non rende confrontabili foto di giorni diversi.
