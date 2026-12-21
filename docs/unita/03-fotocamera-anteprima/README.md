# Unità 03 — permesso fotocamera + anteprima CameraX

## Cosa e perché
Il segnaposto della schermata di scatto diventa l'anteprima della fotocamera posteriore, in 4:3 e intera
(bande nere se serve): mostra esattamente ciò che verrà scattato. All'apertura si chiede il permesso CAMERA;
negato e negato per sempre sono spiegati in italiano (il secondo con "Apri impostazioni"). La fotocamera si
libera uscendo (BACK), va in background con l'app (HOME) e regge rotazione e riavvio del processo. Niente scatto,
overlay o salvataggio (unità 08–10).

## Come rivederla
`git log --oneline develop..HEAD` (un commit per passo), poi:
1. `gradle/libs.versions.toml`, `app/build.gradle.kts`: CameraX 1.7.0 (4 moduli, un `version.ref`), lifecycle 2.11.1, `androidx.test:rules`.
2. `navigation/AppNavigation.kt`: `entryDecorators` (il ViewModel vive quanto la voce del back stack).
3. `AndroidManifest.xml`, `res/values/strings.xml`: permesso, `uses-feature`, testi italiani.
4. `ui/camera/CameraPermission.kt`: i 4 stati, `rememberCameraPermission()` (stato + richiesta) e `CameraPermissionMessage` (stateless).
5. `ui/camera/CameraViewModel.kt`: `Preview`, `StateFlow`, `bindToCamera` con `try/finally`. È il file con più cose da capire.
6. `ui/camera/CameraScreen.kt`: unisce permesso, ViewModel e `CameraXViewfinder`.
7. `androidTest/…`: `NavigationTest` (ora con permesso), `CameraPreviewTest`, `CameraPermissionMessageTest`.

## Verifiche (emulatore API 36, camera posteriore `virtualscene`)
- `verifica.sh` OK; `verifica.sh connectedDebugAndroidTest`: 5 test passati (1 + 1 + 3).
- Debug a mano, con `permesso.sh reset` prima di ogni caso: dialogo → "While using the app" → anteprima 4:3;
  "Don't allow" → messaggio + "Riprova" → di nuovo rifiuto → negato per sempre con "Apri impostazioni" (apre la scheda
  dell'app); `permesso.sh grant` + BACK → anteprima senza riavvio. `permesso.sh fisso` + apertura → subito "negato per sempre".
- Rilascio (`fotocamera.sh`): attiva → `in uso`; BACK → `libera`; HOME → `libera` dopo 2-3 s e `in uso` al ritorno;
  rotazione 1 e 0 → resta `in uso`, nessun nuovo dialogo, anteprima ancora 4:3; `riavvia-processo.sh` → l'app riparte sulla
  schermata di scatto (back stack salvato) e la camera si ri-collega; `kill -9` con camera attiva → `libera`.
- Release (`assembleRelease`, `controlla-dex.sh` → dex OK, `installa.sh release`): stesso percorso, nessun crash
  né `ClassNotFound`/`NoSuchMethod` in logcat. Nessuna regola keep aggiunta. Screenshot in `verifiche/03/` (fuori da git).
- Da provare sul Pixel con Mirko: anteprima, permesso (anche negato per sempre), rotazione, rilascio (la camera
  si spegne quando esce dalla schermata: spia verde della privacy che scompare).

## Decisioni prese in autonomia
- **`unbind` dentro `withContext(NonCancellable + Dispatchers.Main.immediate)`**: il piano prevedeva `unbind` nel
  `finally`; con `createAndroidComposeRule` v2 un test ha mostrato che CameraX lo rifiuta fuori dal main thread
  (`Not in application's main thread`). Scartato: lasciare `unbind` nudo (funziona solo se la cancellazione arriva dal main).
- Il `finally` azzera anche `surfaceRequest` (altrimenti la vista terrebbe una richiesta ormai conclusa).
- **`Scaffold` + `TopAppBar`** per il titolo "Quadro N" (come la lista: gestisce le barre di sistema in edge-to-edge)
  invece di un `Text` libero. L'anteprima sta in un `Box` nero sotto la barra.
- **Test con `createAndroidComposeRule` v2** (`...junit4.v2`): la versione v1 è deprecata (avvisi del compilatore); anche
  `NavigationTest` è stato migrato. Differenza: dispatcher `Standard` invece di `Unconfined`.
- `CameraPermission` è una classe semplice (`state` + `request`) restituita da `rememberCameraPermission()`, non un
  `Stable` con lambda separate: un solo oggetto da passare.
- `scripts/fotocamera.sh` ha ricevuto l'argomento `libera|uso` (attende fino a 8 s): dopo HOME la camera si libera in 2-3 s.

## Cose da sapere
- Revocare il permesso (`permesso.sh revoke|reset`) uccide l'app; il test strumentato non può farlo (ucciderebbe il test).
- Il ViewModel non sopravvive alla morte del processo, ma il back stack sì: per questo dopo `riavvia-processo.sh` l'app
  riapre la schermata di scatto e ricrea tutto da capo.

## Concetti
Nuovi: [permessi-runtime](../../concetti/permessi-runtime.md) · [viewmodel-e-stateflow](../../concetti/viewmodel-e-stateflow.md) ·
[coroutine-e-cancellazione](../../concetti/coroutine-e-cancellazione.md) · [camerax-e-lifecycle](../../concetti/camerax-e-lifecycle.md).
Esistenti: [composable-e-stato](../../concetti/composable-e-stato.md) · [activity-e-rotazione](../../concetti/activity-e-rotazione.md) ·
[navigation3](../../concetti/navigation3.md) · [test-strumentati-compose](../../concetti/test-strumentati-compose.md) ·
[strings-xml](../../concetti/strings-xml.md) · [gradle-e-version-catalog](../../concetti/gradle-e-version-catalog.md).
