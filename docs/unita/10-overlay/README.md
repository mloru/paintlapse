# Unità 10 — overlay dell'ultimo scatto con opacità regolabile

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

## Decisioni prese in autonomia
- **Slider deprecato:** Material3 segnala come deprecato lo `Slider(value, onValueChange, …)` in favore di quello con `SliderState`
  (il valore sta dentro lo slider). Ho tenuto il primo con `@Suppress("DEPRECATION")`: il valore vive nel ViewModel (un'unica fonte
  di verità, salvataggio a gesto finito). Alternativa: `rememberSliderState` + sincronizzazione col ViewModel, più codice per lo stesso effetto.
- **Slider disattivato con l'overlay nascosto** (`enabled = visible`): ritoccare l'opacità senza vedere nulla confonderebbe. Il pannello
  resta, per poter premere «Mostra».
- **Pannello solo con overlay caricato:** se la foto manca o non si decodifica non compaiono né slider né suggerimento (non è un primo
  scatto). `hasPreviousShot` è `null` finché il DB non risponde: niente lampeggio del suggerimento.
- **Pannello sovrapposto all'anteprima:** sul Pixel/emulatore (schermo lungo) copre ~110 px in basso dell'anteprima, semitrasparente.
  Alternativa: spostare tutto sotto l'anteprima, ma su schermi corti non c'è posto.

## Concetti
[semantica-e-accessibilita.md](../../concetti/semantica-e-accessibilita.md) (nuovo), [bitmap-e-memoria.md](../../concetti/bitmap-e-memoria.md)
(bitmap hardware), [camerax-e-lifecycle.md](../../concetti/camerax-e-lifecycle.md) (campo visivo, `cropRect`),
[sharedpreferences.md](../../concetti/sharedpreferences.md), [viewmodel-e-stateflow.md](../../concetti/viewmodel-e-stateflow.md).
