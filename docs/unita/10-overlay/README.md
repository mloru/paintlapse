# Unità 10 — overlay dell'ultimo scatto con opacità regolabile

> **Dal 26/12/2026** la foto guida non è più sempre l'ultima: è l'ultima allineata e intera; se non c'è, una tagliata che lei ha tenuto; poi una ancora
> in attesa del controllo; altrimenti niente. Mai una esclusa dal video. Regola: `overlaySession` in `CameraViewModel.kt`, test `OverlaySessionTest`.

## Cosa e perché
Nella schermata di scatto, sopra l'anteprima, compare la foto dell'**ultima sessione** del quadro con opacità regolabile
(default 40%, ricordata tra le sessioni) e un tasto «Nascondi»/«Mostra». Al primo scatto (tela vuota) niente overlay: un testo
«Primo scatto: fotografa la tela ancora vuota». Serve a rifare l'inquadratura di prima. In più il FAB «Nuovo quadro» ora è leggibile
da uiautomator/TalkBack. **Schema Room invariato** (`controlla-schema.sh` OK), nessuna libreria nuova.

## Come rivederla
`git log --oneline develop..HEAD`, poi:
1. `ui/paintings/PaintingListScreen.kt` (FAB: `semantics`) e `androidTest/.../ui/PaintingListScreenTest.kt`.
2. `photo/PhotoSizing.kt` (`fitWithin`) + `test/.../PhotoSizingTest.kt`; `ui/camera/OverlaySettings.kt` (store); `AppContainer.kt`.
3. `ui/camera/CameraViewModel.kt`: `loadOverlay` (flusso → `mapLatest` → `decodeOverlay`), opacità, `logFieldOfView`.
4. `ui/camera/CameraScreen.kt`: `Image` dell'overlay nello stesso `Box` dell'anteprima, `OverlayControls`, `FirstShotHint`.
5. `androidTest/.../CameraOverlayTest.kt`, `ResetAppDatabaseRule.kt` (azzera anche le prefs «overlay»).
6. Strumenti (già in `develop`): `scripts/confronta-screenshot.sh`, `scripts/slider.sh`.

## Verifiche (emulatore API 36)
- `verifica.sh assembleDebug lint testDebugUnitTest connectedDebugAndroidTest`: OK, **59 test strumentati**, nessun avviso.
  `CameraOverlayTest` (4): overlay presente e slider «40%», Nascondi/Mostra, primo scatto senza overlay né slider (con suggerimento),
  file mancante senza crash, `SetProgress(0.7)` → una nuova istanza dello store legge 0.7 (e `onValueChangeFinished` scatta).
- **A mano, debug:** nuovo quadro (primo scatto: solo il suggerimento) → scatto → riapro: overlay al 40%, pannello «Foto precedente 40%»
  (`verifiche/10/overlay-40.png`). Slider al 100% e «Nascondi»: `confronta-screenshot.sh` nella parte statica della scena
  (x 0–560, y 540–1830) dà spostamento **dx=1 dy=0 px** (picco 0,33). Attenzione: la camera virtuale **non è ferma** (il televisore
  e i riquadri colorati si animano, e la vista deriva di 0–3 px tra due fotogrammi consecutivi); il rumore di fondo tra due
  anteprime è dx=0 dy=-3, quindi l'allineamento è dentro il rumore. A occhio combacia.
- **Slider 70% → `riavvia-processo.sh`:** l'app si riapre sulla schermata di scatto e mostra «70%» (valore ricordato).
- **File mancante** (foto spostata con `run-as`): niente overlay, nessun crash, `W CameraViewModel: overlay non leggibile`. Ripristinato.
- **`ciclo-camera.sh`:** tutti i passi OK. **Log `PaintLapseCamera`:**
  `cropRect Preview [0,0][1280,960] (buffer 1280x960, aspetto 1.333), ImageCapture [0,0][1280,960] (buffer 1280x960, aspetto 1.333)`:
  entrambi coprono l'intero buffer, stesso campo visivo.
- **Release:** `assembleRelease`, `controlla-dex.sh` → `dex OK`, `installa.sh release` (firma diversa dal debug: disinstallato,
  solo emulatore), primo scatto, riapro: overlay al 40%, secondo scatto → «2 sessioni», nessun crash.

## Da provare sul Pixel / A25 (Serve Mirko)
- Log `PaintLapseCamera` con i due `cropRect` e gli aspetti: se compare `campo visivo diverso` l'overlay sarà disallineato
  (rischio: 50 MP in remosaic). Overlay allineato tenendo il telefono fermo; fluidità dello slider; memoria
  (`adb shell dumpsys meminfo it.mirkolorusso.paintlapse` con overlay aperto). Criterio feature 1: 20 scatti a mano libera.

## Dopo le prove sul Pixel (22/12/2026, branch `fix/prove-pixel`)
- Non era chiaro a cosa servisse lo slider: ora si legge «Basta avvicinarsi alla foto precedente» e «Opacità della foto precedente: N%»
  (testo proposto da Mirko).
- Scritte accorciate il 27/12/2026 per fare posto a «Contorno» (unità 18).
- Guida ed etichetta stanno su due righe **accanto** a «Nascondi». Con la guida su una riga propria il pannello copriva il bordo basso della
  tela: ~4% sul Pixel, fino all'8% su uno schermo come l'A25 (1080×2340) a densità 450 con la barra a tre tasti. Ora in quel caso è il 3%, e
  zero a densità 420.
- **Attenzione:** l'AVD A25 usa densità 320, più bassa di quella attesa sul telefono vero: per i controlli di spazio provare anche
  `adb shell wm density 420` e `450` (poi `reset`) e la barra a tre tasti.
- Sul Pixel overlay e foto combaciano (scala 1.0000).

## Decisioni prese in autonomia
- **Slider con `SliderState`:** Material3 depreca `Slider(value, …)`. Uso quello con `SliderState`, riallineato a ogni ricomposizione
  (`state.value = opacity`): la fonte di verità resta il ViewModel (salvataggio a gesto finito), niente `@Suppress`.
- **Slider disattivato con l'overlay nascosto** (`enabled = visible`): ritoccare l'opacità senza vedere nulla confonderebbe. Il pannello
  resta, per poter premere «Mostra».
- **Pannello solo con overlay caricato:** se la foto manca o non si decodifica non compaiono né slider né suggerimento (non è un primo
  scatto). `hasPreviousShot` è `null` finché il DB non risponde: niente lampeggio del suggerimento.
- **Anteprima allineata in alto:** `CameraXViewfinder` e overlay usano `Alignment.TopCenter` (devono restare identici): il nero che
  avanza sta sotto e ospita pannello e pulsante, senza coprire il bordo inferiore della tela. Su schermi molto corti la sovrapposizione
  resterebbe possibile, ma minore di prima.

## Concetti
[semantica-e-accessibilita.md](../../concetti/semantica-e-accessibilita.md) (nuovo), [bitmap-e-memoria.md](../../concetti/bitmap-e-memoria.md)
(bitmap hardware), [camerax-e-lifecycle.md](../../concetti/camerax-e-lifecycle.md) (campo visivo, `cropRect`),
[sharedpreferences.md](../../concetti/sharedpreferences.md), [viewmodel-e-stateflow.md](../../concetti/viewmodel-e-stateflow.md).
