# Unità 08 — scatto, riduzione a ~2000 px, salvataggio in `filesDir`

## Cosa e perché
Nella schermata camera (ora col titolo vero del quadro) un pulsante circolare «Scatta» cattura una foto, la riduce a 2000 px
sul lato lungo con l'orientamento giusto, la salva in `filesDir/paintings/<id>/<timestamp UTC>.jpg` in modo atomico e registra
la `Session`; la prima foto diventa il riferimento del quadro (già gestito da `addSession`). Dopo ~1 s di conferma «Foto
salvata» si torna alla lista, che mostra «N sessioni». Errori in italiano (snackbar), mai crash. Nessuna libreria nuova,
**schema Room invariato** (`controlla-schema.sh` OK, `1.json` intatto): `ae_locked`/`awb_locked` si salvano `false` finché
l'unità 09 non implementa il blocco.

## Come rivederla
`git log --oneline develop..HEAD`, poi:
1. `photo/PhotoSizing.kt` e `ShotFiles.kt` (funzioni pure) + `test/.../photo/*Test.kt`.
2. `photo/ShotSaver.kt`: `captureAndSave` (cattura → `saveFromFile`), `writeScaledJpeg`, rename atomico, `cleanUp`, `ShotError`.
   Poi `data/PaintingRepository.addSession(takenAt)` e `AppContainer.shotSaver` / `cleanUpShots()` (chiamata da `PaintLapseApp`).
3. `ui/camera/CameraViewModel.kt`: `ImageCapture`, `capture(rotation)`, stato (`cameraReady`, `saving`, `saved`, `error`), factory.
4. `ui/camera/CameraScreen.kt` (pulsante, conferma, snackbar) e `navigation/AppNavigation.kt` (`onShotSaved`).
5. `ui/paintings/PaintingListViewModel.create` (eccezioni catturate, `createFailed`) e il messaggio in `PaintingListScreen`.
6. Test: `androidTest/.../photo/ShotSaverTest.kt` (immagini sintetiche), `CaptureTest.kt` (scatto vero), `ui/PaintingListViewModelTest.kt`.
7. `scripts/foto.sh` (merge `chore/strumenti-foto`, già in `develop`).

## Verifiche (emulatore API 36, build debug se non detto)
- `verifica.sh assembleDebug lint testDebugUnitTest connectedDebugAndroidTest`: OK, **44 test strumentati** (34 prima), JVM OK.
  `ShotSaverTest`: JPEG 4080×3060 con EXIF 6 → file **1500×2000**, rosso in alto a destra (orientamento giusto), nessun `.tmp`,
  sorgente intatta, nessun EXIF nel file, sessione e riferimento corretti, `takenAt` = data nel nome; secondo scatto: riferimento
  invariato; 800×600 non ingrandita; quadro inesistente / file illeggibile / poco spazio → errore mappato e **nessun file**;
  pulizia: `.tmp` vecchio e cache orfana tolti, `.tmp` recente e `.jpg` intatti.
- A mano con `foto.sh` (dopo le correzioni della revisione): con `ruota.sh 0` e con `ruota.sh 1` lo scatto è sempre 960×1280, senza
  EXIF (Pillow: 0 tag): la schermata di scatto resta in verticale e la lista ruota liberamente. Un solo bind della camera per
  apertura (log `PaintLapseCamera`), nessun ciclo di ricreazione. `cache/scatti/` vuota, nessun `.tmp`. Nota: con la rotazione
  bloccata da `ruota.sh` il sistema riporta `user_rotation` a 0 quando si apre la schermata di scatto (è il sistema, non l'app). Le foto sono piccole (1280×960) perché la camera virtuale non fa di più: **i 2000 px reali si vedono solo sul Pixel**.
- **Doppio/triplo tocco** (3 tap in una sola `adb shell`): una sola sessione.
- **Scatto + rotazione subito**: `ImageCaptureException: Camera is closed` (`ERROR_CAMERA_CLOSED`), snackbar «La fotocamera si è
  chiusa durante lo scatto. Riprova.», nessun file, nessun crash. Stesso esito con BACK nel primo secondo (la cattura dura ~1,4 s
  con `MAXIMIZE_QUALITY`).
- **BACK dopo la cattura** (1,6 e 1,9 s dal tocco): la sessione compare in lista (5 sessioni, 5 file). Il tratto «cattura finita,
  record non ancora scritto» dura pochi ms e a mano non si centra: lo garantisce la struttura (`async` nello scope applicativo).
- `riavvia-processo.sh`: sessioni e file intatti; `ciclo-camera.sh`: OK; pulizia all'avvio provata (`.tmp` del 2020 e file in
  `cache/scatti` spariti, `.tmp` recente tenuto).
- **Release (R8)**: `assembleRelease`, `controlla-dex.sh` (dex OK), `installa.sh release`: nuovo quadro, tre scatti (due in
  verticale, uno con ruota.sh 1) → «3 sessioni», log senza errori. `run-as` non esiste in release, quindi dimensioni e file
  della release non sono ispezionabili: vale la verifica in debug.

## Decisioni prese in autonomia
- **`ExposureLock` in `photo/`** invece che nel ViewModel: lo usa `ShotSaver`, non dovrebbe dipendere dalla UI. L'unità 09 lo
  imposta nel ViewModel (`exposureLock`, ora `ExposureLock()` = `false/false`).
- **Snackbar in alto**, dentro il box della camera, non nel posto predefinito di `Scaffold`: in basso copriva il pulsante per 4 s
  e impediva di riprovare subito. Scartato: lasciarla in basso con il pulsante spostato.
- **Schermata di scatto bloccata in verticale** (decisione del coordinatore dopo la revisione): `DisposableEffect` che imposta
  `requestedOrientation = PORTRAIT` e all'uscita ripristina il valore del manifest (la lista resta libera di ruotare);
  `targetRotation` di `Preview` e `ImageCapture` è sempre `ROTATION_0`. Se lei tiene il telefono di traverso, **tutte** le foto
  del quadro sono ruotate allo stesso modo (l'overlay dell'unità 10 combacia); il raddrizzamento arriva con l'allineamento
  (feature 2). Scartato: leggere la rotazione del display al tocco (cambiava a caso tra le sessioni, e ruotare durante la cattura
  perdeva lo scatto) e registrarla nella `Session` (migrazione). Il pulsante orizzontale aggiunto nell'unità è stato tolto.
- Rischio del piano (`info.size` con EXIF ruotato): **non esiste**, `info.size` è già nelle dimensioni orientate; nessun ripiego
  con `setTargetSampleSize`.
- Se `target.exists()` si rifiuta (`ATOMIC_MOVE` su Linux sovrascriverebbe in silenzio): due scatti nello stesso millisecondo sono
  impossibili a mano, ma meglio un errore che una foto persa.
- `ResetAppDatabaseRule` cancella anche le foto dell'app di debug: sul Pixel i test strumentati svuotano anche `files/paintings/`.

## Da provare sul Pixel (con Mirko)
Risoluzione nel log (`adb logcat -s PaintLapseCamera`: 50 MP o no?), file a 2000 px, tempo di scatto+salvataggio, orientamento
con il telefono di traverso e con la rotazione automatica spenta (la schermata resta verticale, la foto è sempre 3:4), ~0,5–1 MB a foto. Se lo scatto a piena
risoluzione fosse lentissimo: `ResolutionSelector` limitata a 4000×3000 solo per `ImageCapture`.

## Concetti
Nuovi: [file-privati-e-scrittura-atomica.md](../../concetti/file-privati-e-scrittura-atomica.md),
[bitmap-e-memoria.md](../../concetti/bitmap-e-memoria.md). Estesi: [camerax-e-lifecycle.md](../../concetti/camerax-e-lifecycle.md)
(`ImageCapture`, `targetRotation`), [coroutine-e-cancellazione.md](../../concetti/coroutine-e-cancellazione.md) (lavoro nello scope
applicativo). Già presenti: [viewmodel-e-stateflow.md](../../concetti/viewmodel-e-stateflow.md),
[application-e-di-manuale.md](../../concetti/application-e-di-manuale.md), [io-bloccante-dispatchers-io.md](../../concetti/io-bloccante-dispatchers-io.md).
