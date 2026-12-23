# Unità 08 — scatto, riduzione a ~2000 px, salvataggio in `filesDir`

## Obiettivo
Nella schermata camera (titolo reale del quadro) un grande pulsante «Scatta» cattura una foto, la riduce a 2000 px sul lato lungo
con l'orientamento giusto, la salva in `filesDir/paintings/<id>/` in modo atomico e registra la `Session` (il primo scatto diventa
il riferimento, già gestito da `addSession`). Breve conferma, poi ritorno alla lista con il conteggio aggiornato. Nessun crash:
errori in italiano. Nessuna libreria nuova: CameraX 1.7.0 è l'ultima stabile e ha già la `suspend fun ImageCapture.takePicture
(OutputFileOptions)` (camera-core, `ImageCaptureExt.kt`); `ImageDecoder` ed `ExifInterface` del framework bastano con minSdk 36.

## Decisioni
- **`ImageCapture` nel `CameraViewModel` accanto a `Preview`**, stessa `CAMERA_RESOLUTION`, `FLASH_MODE_OFF` esplicito (riflessi
  sulla tela); bind `bindToLifecycle(…, preview, imageCapture)`, unbind di entrambi nel `finally` esistente (main thread). Log della
  `resolutionInfo` scelta (tag `PaintLapseCamera`) per sapere cosa danno Pixel e A25.
- **`CAPTURE_MODE_MAXIMIZE_QUALITY`**: soggetto fermo, uno scatto per sessione; contano rumore e dettaglio per allineamento e
  confronto (feature 2 e 4), non qualche centinaio di ms. Scartato `MINIMIZE_LATENCY` (pensato per soggetti in movimento).
  JPEG intermedio a qualità di default (100): è temporaneo e viene ricompresso.
- **Scatto su file temporaneo, poi riduzione** (`cacheDir/scatti/<uuid>.jpg` → decodifica ridotta → JPEG finale). CameraX scrive
  l'EXIF di orientamento corretto e `ImageDecoder` lo applica da solo: un solo punto in cui l'orientamento viene gestito.
  Scartato lo scatto in memoria (`ImageProxy` + `rotationDegrees`): JPEG intero nell'heap e rischio di doppia rotazione se l'HAL
  scrive già l'EXIF.
- **Rotazione = rotazione del display letta al tocco** (`LocalView.current.display.rotation` → `imageCapture.targetRotation`
  subito prima di `takePicture`): ciò che si vede è ciò che si salva, quindi l'overlay dell'unità 10 combacia senza conti; copre
  anche i giri di 180° (che non ricreano l'Activity). Scartato `OrientationEventListener` (consigliato dalla doc CameraX): con il
  telefono piatto sopra la tela dà `UNKNOWN` e l'orientamento cambierebbe tra sessioni; con rotazione automatica spenta la foto
  non corrisponderebbe all'anteprima. L'orientamento finale della tela lo fisserà il ritaglio della feature 2.
- **Memoria**: `ImageDecoder.decodeBitmap` con `setTargetSize` calcolato dall'header (`info.size`) e `ALLOCATOR_SOFTWARE`
  (serve a `compress`): libjpeg decodifica già scalato, mai 50 MP in RAM. Calcolo puro `scaledToLongSide(PixelSize, 2000)`
  (mai ingrandire, proporzioni mantenute, arrotondamento) in una data class propria: `android.util.Size` non gira nei test JVM.
- **JPEG finale qualità 90**, senza EXIF (`Bitmap.compress` non ne scrive: niente orientamento da reinterpretare, niente
  metadati). ~0,5–1 MB a foto. Scartato 95+: file quasi doppi senza differenza visibile.
- **Nome e path**: `paintings/<paintingId>/<yyyyMMdd-HHmmss-SSS>.jpg` (UTC, ordinabile, dal momento dello scatto), relativo a
  `filesDir` come vuole `Session`. `addSession` riceve un `takenAt` opzionale (default `now`): data del file e del record coincidono.
  Scartato l'id della sessione nel nome (non esiste prima dell'insert).
- **Scrittura atomica**: `<nome>.jpg.tmp` → `compress` (esito `false` = errore) → `fd.sync()` → `Files.move(ATOMIC_MOVE)` (il nome
  finale non deve esistere) → `addSession` (transazione). Se il DB fallisce si cancella il file finale; il temporaneo di CameraX si
  cancella sempre (`finally`).
- **Il salvataggio sopravvive alla schermata**: `ShotSaver` (in `AppContainer`, scope applicativo) esegue cattura + salvataggio in
  `appScope.async(Dispatchers.IO)`; il ViewModel fa solo `await()`. Se lei esce (BACK) dopo la cattura, la foto viene salvata
  comunque e la lista si aggiorna da sola. Se la camera si chiude *durante* la cattura (BACK o rotazione nel primo mezzo secondo)
  CameraX fallisce con `ERROR_CAMERA_CLOSED`: nessun file, messaggio «riprova». Scartati `viewModelScope` (BACK = scatto perso a
  metà) e WorkManager (sopravvive alla morte del processo, ma per ~1 s di lavoro è troppa macchina).
- **Pulizia all'avvio** (da `PaintLapseApp`, in background): cancella `cacheDir/scatti/*` e `paintings/*/*.tmp` più vecchi di 10 min
  (non tocca un salvataggio in corso). Non si cancellano mai i `.jpg` non referenziati: un bug nel confronto dei path cancellerebbe
  foto vere. Resta una finestra di pochi ms (rename fatto, commit no, processo ucciso) che lascia un `.jpg` orfano innocuo.
- **AE/AWB**: lo schema ha `ae_locked`/`awb_locked` NOT NULL (niente `null` senza migrazione): si salva `false`/`false` (= serve la
  normalizzazione, vero finché non c'è il blocco). Punto d'innesto: `data class ExposureLock(ae, awb)` nel ViewModel, default
  `false`, passato a `ShotSaver`; l'unità 09 lo imposta dopo il bind.
- **Interfaccia**: pulsante circolare da 80 dp in basso al centro (`contentDescription` «Scatta»), abilitato solo con camera
  collegata; durante il salvataggio disabilitato con `CircularProgressIndicator` + guardia nel ViewModel (niente doppio scatto).
  Errori con `Snackbar`. Spazio libero < 100 MB → messaggio dedicato prima di scattare.
- **Dopo lo scatto si torna alla lista**: conferma «Foto salvata» sull'anteprima per ~1 s, poi `onShotSaved()` → pop del back stack
  (evento come stato, consumato, come `openCamera`). Uno scatto per sessione: la lista con «N sessioni» è la conferma naturale e la
  camera si spegne. Scartato restare in camera (invita a scatti doppi, che in 1.0 non si cancellano). «Rifai» con cancellazione:
  idea futura.
- **Titolo reale**: `CameraViewModel(paintingId, repository, shotSaver)` con factory (`rememberCameraViewModel`, come la lista);
  `title` da `observePainting(id)`. Nota 08 del backlog: anche `PaintingListViewModel.create` cattura le eccezioni (messaggio).

## Passi (un commit ciascuno)
1. `photo/PhotoSizing.kt` (`PixelSize`, `scaledToLongSide`) e `photo/ShotFiles.kt` (nome da `Instant`, path relativo); test JVM.
2. `PaintingRepository.addSession(takenAt = …)`; `photo/ShotSaver.kt` (decodifica ridotta, scrittura atomica, sessione, pulizia,
   errori come `sealed interface ShotError`); `AppContainer.shotSaver`; pulizia in `PaintLapseApp`; test strumentato `ShotSaverTest`.
3. `CameraViewModel`: factory, `title`, `ImageCapture` nel bind/unbind, `capture(rotation)`, stato (salvataggio, salvato, errore),
   `ExposureLock`. `ResetAppDatabaseRule` cancella anche `filesDir/paintings/` e `cacheDir/scatti/`.
4. `CameraScreen`: titolo, pulsante, avanzamento, conferma, `Snackbar`; `AppNavigation` (`onShotSaved`); `strings.xml`;
   `CameraPreviewTest` e `NavigationTest` cercano il titolo vero; nuovo `CaptureTest` end-to-end.
5. `PaintingListViewModel.create`: eccezioni catturate, messaggio in lista.
6. README dell'unità e concetti.

## File toccati
Nuovi: `photo/PhotoSizing.kt`, `ShotFiles.kt`, `ShotSaver.kt`; test `test/.../photo/PhotoSizingTest.kt`, `ShotFilesTest.kt`,
`androidTest/.../photo/ShotSaverTest.kt`, `CaptureTest.kt`. Modificati: `data/PaintingRepository.kt`, `AppContainer.kt`,
`PaintLapseApp.kt`, `ui/camera/CameraViewModel.kt`, `CameraScreen.kt`, `navigation/AppNavigation.kt`, `ui/paintings/
PaintingListViewModel.kt` (+ schermata per il messaggio), `res/values/strings.xml`, `ResetAppDatabaseRule.kt`, `CameraPreviewTest.kt`,
`NavigationTest.kt`. Schema Room invariato (`1.json` intatto).

## Verifica
- `ShotSaverTest` (immagine sintetica): JPEG 4080×3060 con quadrante rosso in alto a sinistra ed EXIF orientation 6 → file 1500×2000,
  rosso in alto a destra, nessun `.tmp`, temporaneo sorgente cancellato, sessione + riferimento; secondo scatto: riferimento
  invariato; quadro inesistente → eccezione mappata, nessun file; immagine piccola (800×600) non ingrandita.
- `CaptureTest` (virtualscene): quadro seminato → «Scatta» → torna alla lista con «1 sessione» → file presente.
- `scripts/verifica.sh assembleDebug lint testDebugUnitTest connectedDebugAndroidTest`.
- A mano (debug, `installa.sh debug`): scatto verticale e `ruota.sh 1` + scatto orizzontale → `foto.sh 08` (dimensioni, nessun EXIF,
  immagine diritta aprendo il file); `tocca.sh Scatta` + subito `ruota.sh 1` → nessun crash, salvato o messaggio, niente `.tmp`;
  `tocca.sh Scatta` + subito BACK → in lista compare la sessione; `riavvia-processo.sh` → dati e file intatti; `ciclo-camera.sh` OK.
- Release: `assembleRelease`, `controlla-dex.sh`, `installa.sh release`, uno scatto, logcat senza crash.
- Pixel (con Mirko): risoluzione registrata nel log, file a 2000 px, tempo di salvataggio, orientamento nelle 4 rotazioni.

## Rischi
- `info.size` di `ImageDecoder` con EXIF ruotato (dimensioni già orientate o no): lo decide `ShotSaverTest`; ripiego:
  `setTargetSampleSize` + scala esatta.
- L'A25 potrebbe offrire 50 MP come 4:3 massimo (scatto lento, file temporaneo da ~20 MB): lo dirà il log; ripiego: `ResolutionStrategy`
  limitata a 4000×3000 solo per `ImageCapture`.
- Sull'emulatore la camera dà foto piccole: la riduzione a 2000 px si prova solo con l'immagine sintetica e sul Pixel.
- Rotazione durante la cattura vera e propria perde lo scatto (unbind): messaggio e nuovo tentativo, accettato.
- Errore dopo che lei è uscita dalla schermata: solo log (nessuna schermata a cui mostrarlo).
- `ResetAppDatabaseRule` ora cancella anche le foto dell'app di debug sul Pixel (mai sul Samsung).

## Concetti per il README
Nuovi: `file-privati-e-scrittura-atomica.md` (`filesDir`/`cacheDir`, tmp + fsync + rename, `run-as`; paragone: `Storage::put` e
`rename` in PHP), `bitmap-e-memoria.md` (`ImageDecoder`, decodifica ridotta, EXIF, heap; paragone: Intervention Image con un
`memory_limit` stretto). Da estendere: `coroutine-e-cancellazione.md` (lavoro nello scope applicativo che sopravvive alla
schermata), `camerax-e-lifecycle.md` (secondo use case, `targetRotation`, capture mode). Già presenti: `viewmodel-e-stateflow.md`,
`application-e-di-manuale.md`, `io-bloccante-dispatchers-io.md`, `room.md`, `test-strumentati-compose.md`, `strings-xml.md`.

## Strumenti proposti
- `scripts/foto.sh [NN]` (solo build debug): con `run-as` elenca `files/paintings/**` (dimensioni) e `cache/scatti/`, segnala `.tmp`,
  copia l'ultima foto in `verifiche/NN/` e stampa larghezza×altezza e orientamento EXIF (`python3 -I` + Pillow, già installato).
