# Unità 03 — permesso fotocamera + anteprima CameraX

## Obiettivo
Il segnaposto lascia il posto all'anteprima della fotocamera posteriore, in 4:3 e intera (`Fit`):
mostra esattamente ciò che verrà scattato. All'apertura si chiede il permesso CAMERA; negato e negato
per sempre sono spiegati in italiano. La fotocamera si rilascia uscendo e regge la rotazione.
Niente scatto, overlay o salvataggio (unità 08–10).

## Decisioni (versioni verificate il 2026-12-21 su Google Maven)
- **CameraX 1.7.0** (`camera-core`, `-camera2`, `-lifecycle`, `-compose`, un solo `version.ref`):
  minCompileSdk 36, AGP ≥ 8.9.1, stdlib 2.2.20 (il progetto la risolve già). Scartata: 1.8.0-alpha.
- **`lifecycle-viewmodel-navigation3`, `-viewmodel-compose`, `-runtime-compose`** con `version.ref = "lifecycle"`
  (2.11.1), esplicite perché usate direttamente. Scartate: le 2.12 rc. Solo androidTest:
  **`androidx.test:rules` 1.7.0** (`GrantPermissionRule`).
- **`AppNavigation`**: `entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(),
  rememberViewModelStoreNavEntryDecorator())`. Il ViewModel vive quanto la voce del back stack
  (regge la rotazione, sparisce col back). Scartato: ViewModel legato all'Activity.
- **`CameraViewModel`** (`ui/camera/`): crea una volta il `Preview` con un `ResolutionSelector`
  (`AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY`) messo nella costante `CAMERA_RESOLUTION`,
  che `ImageCapture` riuserà nell'unità 08. Il `SurfaceProvider` scrive in un `MutableStateFlow<CameraUiState>`
  (data class `surfaceRequest: SurfaceRequest?`, `unavailable: Boolean`), esposto come `StateFlow`.
  `suspend fun bindToCamera(appContext, lifecycleOwner)`: `ProcessCameraProvider.awaitInstance` →
  `bindToLifecycle(owner, DEFAULT_BACK_CAMERA, preview)` → `try { awaitCancellation() } finally { provider.unbind(preview) }`.
  `IllegalArgumentException` (nessuna camera posteriore) → `unavailable`; mai catturare `CancellationException`.
  Scartati: `unbindAll()` (toglierebbe i futuri use case); `SessionConfig` (API nuova, pochi esempi;
  Camera2Interop si applica comunque ai builder).
- **Binding dalla UI**: `LaunchedEffect(lifecycleOwner) { vm.bindToCamera(context.applicationContext, lifecycleOwner) }`
  con il `LocalLifecycleOwner` della NavEntry: uscendo, la coroutine è cancellata e scatta `unbind`;
  in background CameraX chiude la camera seguendo il lifecycle. Scartato: `DisposableEffect` + listener del future.
- **Vista**: `CameraXViewfinder(surfaceRequest, contentScale = ContentScale.Fit, alignment = Center)` su
  sfondo nero, `Modifier.testTag("anteprima")`; in alto l'etichetta "Quadro %1$d" (`camera_segnaposto`
  rinominata `camera_titolo`). Rotazione libera. Scartato: bloccare l'orientamento.
- **Permesso nella UI, non nel ViewModel** (servono Activity e `shouldShowRequestPermissionRationale`),
  in `ui/camera/CameraPermission.kt`:
  - `enum CameraPermissionState { GRANTED, NOT_ASKED, DENIED, PERMANENTLY_DENIED }`;
  - `rememberLauncherForActivityResult(RequestPermission())` + `LocalActivity.current`;
  - richiesta automatica una volta sola (flag `rememberSaveable`: la rotazione non la ripete);
  - esito negativo: `DENIED` se `shouldShowRationale`, altrimenti `PERMANENTLY_DENIED`;
  - `LifecycleResumeEffect` ricontrolla al ritorno dalle impostazioni.
  Il composable stateless `CameraPermissionMessage(state, onRetry, onOpenSettings)`: `DENIED` → spiegazione +
  "Riprova"; `PERMANENTLY_DENIED` → spiegazione + "Apri impostazioni" (`ACTION_APPLICATION_DETAILS_SETTINGS`)
  + "Riprova" secondario (un dialogo solo chiuso è indistinguibile). Scartata: accompanist-permissions (in dismissione).
- **Manifest**: `uses-permission CAMERA` + `uses-feature android.hardware.camera required="true"`: fuori dallo
  store non filtra nulla ma documenta il requisito. Scartato: `required="false"` + controllo a runtime.
- **Test strumentati**: `NavigationTest` con `GrantPermissionRule(CAMERA)` e la nuova etichetta (senza
  permesso il dialogo blocca `pressBack`); `CameraPreviewTest`: grant → apre un quadro → `waitUntil` 5 s
  del nodo "anteprima" (lo `SurfaceRequest` è arrivato); `CameraPermissionMessageTest`: testi e click
  dei due stati negati. Il revoke dentro un test uccide il processo: i casi negati veri si provano a mano.

## Passi (un commit ciascuno)
1. Dipendenze (toml, `app/build.gradle.kts`) e decoratori in `AppNavigation`; `verifica.sh`.
2. Manifest, stringhe, `CameraPermission.kt` (stato, messaggio, Preview); `CameraScreen` mostra il messaggio
   o, se concesso, un segnaposto.
3. `CameraViewModel` + `CameraXViewfinder` in `CameraScreen`; `verifica.sh`.
4. Test strumentati (3 classi); `verifica.sh connectedDebugAndroidTest`.
5. Prova a mano su debug e release, screenshot, README e concetti.

## File toccati
`gradle/libs.versions.toml`, `app/build.gradle.kts`, `AndroidManifest.xml`, `res/values/strings.xml`,
`navigation/AppNavigation.kt`, `ui/camera/{CameraScreen,CameraViewModel,CameraPermission}.kt`,
`androidTest/.../{NavigationTest,CameraPreviewTest,CameraPermissionMessageTest}.kt`.

## Verifica (emulatore; screenshot con `screenshot.sh 03 <nome>`)
- `emulatore.sh && verifica.sh`, poi `verifica.sh connectedDebugAndroidTest`.
- Debug a mano, `permesso.sh reset` prima di ogni caso:
  - apri un quadro → dialogo → `tocca.sh "Allow"` → anteprima 4:3 con bande nere (`anteprima`);
  - rifiuta → "Riprova" → rifiuta → negato per sempre (`negato-sempre`) → "Apri impostazioni" apre la
    scheda dell'app → `permesso.sh grant` + BACK → anteprima senza riavvio.
- Rotazione (`ruota.sh 1`, poi 0): anteprima intera, nessun nuovo dialogo (`ruotato`).
- Rilascio: anteprima aperta → `fotocamera.sh` mostra il client; dopo BACK, e a parte dopo HOME → `libera`.
- Release: `verifica.sh assembleRelease && controlla-dex.sh && installa.sh release`, stesso percorso.
- Sul Pixel con Mirko: anteprima, permesso, rotazione, rilascio.

## Rischi
- `uiautomator dump` può non raggiungere l'idle con l'anteprima attiva: usare screenshot e `input keyevent`.
- Dialogo di sistema in inglese sull'emulatore ("Allow"/"Don't allow").
- R8: CameraX porta le sue regole consumer; se la release crasha, leggere lo stack con `mapping.txt` prima di aggiungere keep.
- Alla rotazione unbind → bind può dare un fotogramma nero: accettabile.
- `GrantPermissionRule` lascia il permesso concesso: le prove a mano partono da `permesso.sh reset`.

## Concetti per il README
Nuovi: permessi runtime (contro Gate/Policy), ViewModel e StateFlow (contro un componente Livewire),
coroutine e cancellazione con `try/finally` (contro il PHP sincrono), CameraX use case e lifecycle,
manifest (`uses-permission`, `uses-feature`). Esistenti: `composable-e-stato`, `activity-e-rotazione`,
`navigation3`, `test-strumentati-compose`, `strings-xml`, `gradle-e-version-catalog`.

## Strumenti proposti (branch `chore/`, prima dell'unità)
- `scripts/permesso.sh grant|revoke|reset|fisso|stato [permesso=CAMERA]`: `reset` = revoke +
  `pm clear-permission-flags … user-set user-fixed`; `fisso` = revoke + `set-permission-flags user-fixed`;
  `stato` = riga di `dumpsys package` con i flag.
- `scripts/fotocamera.sh`: da `dumpsys media.camera` stampa `libera` o `in uso: <pacchetto>`.
- `verifica.sh`: con un task `connected*AndroidTest`, se l'app installata non è `DEBUGGABLE`
  la disinstalla prima (nota "strumenti" del BACKLOG).
