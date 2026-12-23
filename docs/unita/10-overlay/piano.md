# Unità 10 — overlay dell'ultimo scatto con opacità regolabile

## Obiettivo
Nella schermata di scatto, sopra l'anteprima, la foto dell'**ultima sessione** del quadro (in 1.0 non allineata) con opacità
regolabile (default 40%, ricordata tra le sessioni) e un tasto per nasconderla al volo. Al primo scatto (tela vuota) niente
overlay, solo un suggerimento. Overlay e anteprima combaciano al pixel quando il telefono è nella stessa posizione. In più: il
FAB «Nuovo quadro» diventa leggibile da uiautomator/TalkBack. Nessuna libreria nuova, **schema Room invariato**.

## Decisioni
- **Quale foto:** `repository.observeSessions(id).map { it.lastOrNull()?.originalPath }.distinctUntilChanged()` + `mapLatest`
  per la decodifica: si aggiorna da sola dopo un nuovo scatto (oggi la schermata si chiude, ma se restasse aperta funziona).
  Ordine identico a `getLast` (taken_at, id). Scartato: `lastSession()` una volta sola (non segue i cambi); query DAO nuova
  (stesso risultato, ~decine di righe per quadro).
- **Dove e come si decodifica:** nel `CameraViewModel`, su `Dispatchers.IO`, con `ImageDecoder` + `setTargetSize` calcolato da
  una funzione pura `fitWithin(foto, limite)` (in `PhotoSizing.kt`, mai ingrandire) col limite = `displayMetrics` (passato dalla
  factory). Allocatore di default (**bitmap hardware**: memoria grafica, non heap). Il ViewModel regge cambi di configurazione;
  dopo la morte del processo si ricarica dal DB. File mancante/illeggibile → nessun overlay, `Log.w`, nessun errore all'utente.
  Scartati: Coil (libreria nuova per un'immagine sola), `produceState` nel composable (ridecodifica a ogni ricreazione).
- **Rilascio:** `onCleared` non fa `recycle()` (Compose potrebbe ancora disegnarlo): basta togliere il riferimento dallo stato.
- **Geometria:** overlay `Image(fillMaxSize, ContentScale.Fit, Alignment.Center)` nello **stesso Box** di `CameraXViewfinder`
  (stessa Fit/Center). Foto 3:4 senza EXIF (unità 08) e superficie dell'anteprima 4:3 ruotata in verticale → stesso rettangolo.
  Camera posteriore: niente specchiatura; `targetRotation` sempre 0 → niente rotazione. **FOV:** Preview e ImageCapture con lo
  stesso `CAMERA_RESOLUTION` 4:3, su sensore 4:3, senza stabilizzazione dell'anteprima (default spento) ricevono tutto l'array
  attivo: stesso campo visivo. Si **verifica** loggando `resolutionInfo.cropRect` di entrambi (devono coprire l'intero buffer) e
  confrontando gli aspetti: se differiscono `Log.w` (sul Pixel/A25 da guardare). Scartato `ViewPort`+`UseCaseGroup` (forza lo
  stesso FOV ritagliando anche la foto: inutile se coincidono già, e cambierebbe le foto salvate).
- **Quando si vede:** solo con `surfaceRequest != null` (non su sfondo nero prima della camera). Non intercetta i tocchi.
- **Opacità:** `Slider` 0–100% a passi di 5 (`steps = 19`), etichetta «Foto precedente» + valore «40%», sopra il pulsante Scatta
  in un pannello scuro semitrasparente in basso (in verticale cade nella banda nera sotto l'anteprima). Valore aggiornato nello
  stato durante il trascinamento, **salvato solo in `onValueChangeFinished`**. Scartato: salvare a ogni tick (scritture inutili).
- **Persistenza:** `OverlaySettingsStore` (`SharedPreferences` «overlay», chiave `opacity` Float, `apply()`: perdere l'ultimo
  valore se il processo muore subito è innocuo), in `AppContainer`, **globale** e non per quadro (lei ha un'abitudine, non un
  valore per tela). Scartato DataStore (dipendenza nuova; SharedPreferences già in uso).
- **Nascondi/Mostra:** `TextButton` «Nascondi»/«Mostra» accanto all'etichetta; stato **non** persistito (riparte visibile:
  così non dimentica l'overlay spento). Scartato «tieni premuto per vedere» (poco scopribile per un'utente non tecnica).
- **Primo scatto:** al posto del pannello un testo «Primo scatto: fotografa la tela ancora vuota».
- **Accessibilità:** slider con `contentDescription` «Opacità della foto precedente» e `stateDescription` «40%»; overlay
  decorativo (`contentDescription = null`, `testTag("overlay")`). **FAB:** l'albero uiautomator mostra il nodo cliccabile
  `NAF=true` con testo vuoto (il `Text` interno di `ExtendedFloatingActionButton` non arriva). Correzione: `Modifier.semantics {
  contentDescription = "Nuovo quadro" }` sul FAB; controllare con `printToLog` che il nodo unito non lo legga due volte (se sì,
  `clearAndSetSemantics { contentDescription; role = Button; onClick }`). Poi togliere da `scripts/README.md` il limite di `tocca.sh`.

## Passi (un commit ciascuno)
1. FAB: semantica + `PaintingListScreenTest` (nodo con content-desc «Nuovo quadro» e azione di clic); `ui.sh` mostra il testo.
2. `fitWithin` + test JVM; `OverlaySettingsStore` + `AppContainer`; `ResetAppDatabaseRule` azzera anche le prefs «overlay».
3. `CameraViewModel`: `overlay: ImageBitmap?`, `opacity`, `overlayVisible`, `hasPreviousShot`; `onOpacityChange/Finished`,
   `toggleOverlay`; caricamento come sopra; log di `cropRect`/aspetti dopo il bind.
4. `CameraScreen`: overlay, pannello (etichetta, slider, Nascondi/Mostra), suggerimento primo scatto; `strings.xml`.
5. Test strumentati `CameraOverlayTest` (vedi Verifica) e aggiornamento dei test esistenti se toccati.
6. README, concetti, aggiornamento `scripts/README.md`.

## File toccati
`ui/camera/CameraViewModel.kt`, `ui/camera/CameraScreen.kt`, nuovo `ui/camera/OverlaySettings.kt` (store), `photo/PhotoSizing.kt`,
`AppContainer.kt`, `ui/paintings/PaintingListScreen.kt`, `res/values/strings.xml`; test: `test/.../photo/PhotoSizingTest.kt`,
`androidTest/.../CameraOverlayTest.kt`, `ResetAppDatabaseRule.kt`, `ui/PaintingListScreenTest.kt`; `scripts/README.md`.

## Verifica
- `verifica.sh assembleDebug lint testDebugUnitTest connectedDebugAndroidTest`. `CameraOverlayTest` (JPEG sintetico 300×400 scritto
  in `filesDir/paintings/<id>/` + `addSession`): overlay presente e slider a «40%»; senza sessioni niente overlay né slider, c'è il
  suggerimento; file mancante → niente overlay, nessun crash; `SetProgress(0.7)` → nuova istanza dello store legge 0.7; «Nascondi»
  toglie il nodo `overlay`, «Mostra» lo rimette.
- Emulatore (debug): `emulatore.sh`, `installa.sh debug`, nuovo quadro, `tocca.sh Scatta` → lista; riapri e scatta di nuovo →
  riapri: `screenshot.sh 10 overlay-40`; slider a 100% e con «Nascondi» → `screenshot.sh 10 overlay-100`/`senza-overlay` (virtualscene
  è ferma: i due devono combaciare; confronto a occhio o con lo strumento proposto sotto); slider a 70% →
  `riavvia-processo.sh` → riapri → `ui.sh` mostra «70%». `ciclo-camera.sh` OK; log `PaintLapseCamera` con i due `cropRect`.
- Release: `assembleRelease`, `controlla-dex.sh`, `installa.sh release`, due scatti, overlay visibile.
- Sul Pixel (Serve Mirko): `cropRect`/aspetti nel log, overlay allineato tenendo il telefono fermo, fluidità dello slider,
  memoria (`adb shell dumpsys meminfo it.mirkolorusso.paintlapse` con overlay aperto); criterio feature 1: 20 scatti a mano libera.

## Rischi
- Preview che ricade su un formato non 4:3 (`FALLBACK_AUTO`) → overlay disallineato: il `Log.w` sugli aspetti lo rivela.
- Sul Pixel ImageCapture a 50 MP in remosaic potrebbe avere un FOV diverso dall'anteprima binned: da guardare nel log/a occhio.
- `SetProgress` del test potrebbe non chiamare `onValueChangeFinished`: in quel caso il test usa `performTouchInput { swipe }`.
- Bitmap hardware: non leggibile pixel per pixel nei test (i test controllano solo la presenza del nodo).

## Concetti per il README
Nuovo: `semantica-e-accessibilita.md` (semantics, merge, contentDescription/stateDescription, TalkBack, uiautomator).
Da estendere: `bitmap-e-memoria.md` (bitmap hardware, decodifica alla dimensione della vista, niente `recycle` con Compose),
`camerax-e-lifecycle.md` (campo visivo, `cropRect`, `ViewPort` scartato). Già presenti: `sharedpreferences.md`,
`viewmodel-e-stateflow.md` (`mapLatest`, `distinctUntilChanged`), `composable-e-stato.md`, `io-bloccante-dispatchers-io.md`.

## Strumenti proposti
- `scripts/confronta-screenshot.sh A.png B.png [x0 y0 x1 y1]`: spostamento stimato tra due screenshot (correlazione di fase,
  `python3 -I` + numpy, già installato) nel rettangolo dato. Serve qui (overlay al 100% contro anteprima) e per la feature 2.
- `scripts/slider.sh "descrizione" PERCENTUALE`: tap alla posizione giusta di uno slider trovato nel dump di `ui.sh`.
