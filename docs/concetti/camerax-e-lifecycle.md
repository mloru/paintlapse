# CameraX: use case e lifecycle

CameraX nasconde Camera2 dietro due idee.

## Use case
Ogni funzione è un "use case" indipendente: `Preview` (anteprima) e `ImageCapture` (scatto, unità 08).
Si **collegano** alla fotocamera insieme con `bindToLifecycle(owner, selettore, preview, ...)`. Il selettore
sceglie la camera (`DEFAULT_BACK_CAMERA`); se non esiste lancia `IllegalArgumentException`.
Paragone: i use case sono come i middleware che si montano sulla stessa richiesta.

## Il lifecycle comanda
Con `bindToLifecycle` CameraX segue il ciclo di vita del `LifecycleOwner`: apre la camera in `STARTED`, la chiude
quando va in background (HOME: dopo 2-3 s), la riapre al ritorno. Non serve gestire `onPause` a mano.
Il `LifecycleOwner` è quello della voce di Navigation 3, non l'Activity: al BACK scende a `CREATED` (CameraX chiude
già la camera) e poi a `DESTROYED`. L'`unbind(preview)` quando la coroutine di binding viene cancellata resta giusto
come pulizia esplicita (azzera anche `surfaceRequest`; vedi [coroutine-e-cancellazione](coroutine-e-cancellazione.md)).
Si tolgono solo i nostri use case (`unbind(preview, imageCapture)`), non `unbindAll()`, per non spegnere quelli di altre schermate.

## Anteprima in Compose
`Preview.setSurfaceProvider { request -> ... }` consegna un `SurfaceRequest`; il ViewModel lo mette nello stato e
`CameraXViewfinder(request, contentScale = Fit)` lo disegna. `Fit` mostra l'immagine **intera** (4:3, bande nere):
ciò che si vede è ciò che verrà scattato. `ResolutionSelector` con `RATIO_4_3_FALLBACK_AUTO_STRATEGY` fissa il formato.

## Verificare che la camera si liberi
`scripts/fotocamera.sh [libera|uso]` legge `dumpsys media.camera` e dice chi ha la camera aperta.

## Scatto: `ImageCapture` (unità 08)
- Stesso `ResolutionSelector` dell'anteprima (4:3): ciò che si vede è ciò che si salva. `FLASH_MODE_OFF` esplicito (riflessi sulla
  tela). `CAPTURE_MODE_MAXIMIZE_QUALITY`: il soggetto è fermo e conta il dettaglio, non qualche centinaio di ms (sull'emulatore
  uno scatto dura ~1 s). `MINIMIZE_LATENCY` è per soggetti in movimento.
- `imageCapture.takePicture(OutputFileOptions)` è una funzione `suspend` (camera-core 1.7): scrive il JPEG in un file e lancia
  `ImageCaptureException` se fallisce. Se la camera si chiude durante lo scatto (BACK) l'errore è
  `ERROR_CAMERA_CLOSED`: nessun file, messaggio «riprova».
- **`targetRotation`** dice a CameraX come scrivere l'EXIF. Qui è sempre `Surface.ROTATION_0` (impostata su `Preview` e `ImageCapture`
  nel builder) e la schermata di scatto è bloccata in verticale (`DisposableEffect` che imposta `requestedOrientation = PORTRAIT`
  e lo ripristina uscendo): ogni foto ha lo stesso orientamento rispetto al telefono. Leggere la rotazione del display al tocco
  non va bene: col telefono piatto sopra la tela resta quella dell'ultima inclinazione e cambia a caso tra le sessioni, e
  l'overlay dell'ultimo scatto (unità 10) risulterebbe ruotato. Un `OrientationEventListener` darebbe `UNKNOWN` da piatto.
- Il log `PaintLapseCamera` riporta la risoluzione scelta da CameraX per scatto e anteprima: sull'emulatore 1280×960, sul Pixel
  e sull'A25 si vedrà se arriva a 50 MP.

## Interop V2, fuoco e blocco AE/AWB (unità 09)
Il `Camera` restituito da `bindToLifecycle` dà `cameraInfo` (caratteristiche, `isFocusMeteringSupported`) e `cameraControl`
(`startFocusAndMetering`, `cancelFocusAndMetering`, `applyCamera2Interop`). Il controllo vive quanto il processo, non quanto il bind:
dopo ogni bind si azzerano opzioni e messa a fuoco rimaste da uno scatto interrotto. Dettagli in
[camera2-interop-e-3a.md](camera2-interop-e-3a.md). `FocusMeteringAction` con `FLAG_AF` e `disableAutoCancel()` mette a fuoco
senza toccare AE/AWB; il risultato (`isFocusSuccessful`) non decide nulla: a fuoco o no, si scatta.

## Campo visivo e overlay (unità 10)
L'overlay dell'ultima foto combacia con l'anteprima solo se anteprima e scatto inquadrano la **stessa porzione di scena**.
`useCase.resolutionInfo` dà `resolution` (il buffer) e `cropRect` (la parte del buffer che CameraX mostra/salva): con lo stesso
`ResolutionSelector` 4:3 sullo stesso sensore, i due `cropRect` coprono l'intero buffer (emulatore: `[0,0][1280,960]` entrambi).
`logFieldOfView` li scrive nel log `PaintLapseCamera` e fa `Log.w` se le proporzioni (lato lungo / corto, indipendenti dalla
rotazione) differiscono di più dell'1%: sul Pixel e sull'A25 va guardato (50 MP in remosaic potrebbero avere un FOV diverso).
Scartato `ViewPort` + `UseCaseGroup`: forza lo stesso FOV ritagliando *anche la foto salvata*, inutile se già coincidono e cambierebbe
le foto. Overlay e `CameraXViewfinder` stanno nello stesso `Box` con la stessa `ContentScale.Fit`/`Center`: stesso rettangolo.
