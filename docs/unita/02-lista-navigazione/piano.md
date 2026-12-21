# Unità 02 — lista dei quadri finta + navigazione (Navigation 3)

## Obiettivo
Il Greeting del wizard lascia il posto a una lista di 3 quadri finti. Il tap su un quadro apre un
segnaposto della fotocamera con l'id; il gesto indietro torna alla lista. Rotazione e morte del
processo non perdono la schermata, né in debug né in release con R8. Le schermate ricevono callback
e non conoscono la navigazione.

## Decisioni (versioni verificate il 2026-12-21, minCompileSdk compatibile con 37.0)
- **Navigation 3 1.2.2** (`navigation3-runtime` e `-ui`). Scartata: 1.3.0-alpha.
- **Plugin `kotlin-serialization`** con `version.ref = "kotlin"` (2.2.10).
- **`kotlinx-serialization-core` 1.9.0**, dichiarata in modo esplicito. La 1.10 o successive vogliono
  stdlib 2.3: scartate.
- **`lifecycle-viewmodel-navigation3` solo nell'unità 03**, quando arriva il primo ViewModel. Scartato:
  aggiungerla subito senza usarla.
- **Chiavi e back stack:**
  - chiavi `@Serializable data object PaintingList : NavKey` e
    `@Serializable data class Camera(val paintingId: Long) : NavKey`;
  - back stack con `rememberNavBackStack(PaintingList)`, poi `NavDisplay` + `entryProvider`.
  - Scartato: `mutableStateListOf`, che perde lo stato alla rotazione.
- **Lista stateless**: `PaintingListScreen(paintings, onPaintingClick: (Long) -> Unit)`, con
  `LazyColumn` di `ListItem`. Dati in `ui/paintings/FakePaintings.kt`, che sparirà nell'unità 07.
  Scartato: un ViewModel per la lista.
- **`CameraScreen(paintingId)` segnaposto**, con testo da `strings.xml` (`%1$d`). Solo il gesto
  indietro, niente freccia: servirebbe `material-icons`.
- **Testi dell'interfaccia in `strings.xml`**, in italiano. `MainActivity` contiene solo
  `enableEdgeToEdge()` + `PaintLapseTheme { AppNavigation() }`.
- **Pulizia del wizard**: via `Greeting`, `ExampleUnitTest` e `ExampleInstrumentedTest`. In `Theme.kt`
  via il controllo `SDK_INT` e gli import inutili.
- **Test strumentato `NavigationTest`** (`createAndroidComposeRule<MainActivity>`):
  lista → clic sul 2° quadro → segnaposto con l'id → `scenario.recreate()` → segnaposto → back → lista.
  Testi letti da `R.string`.

## Passi (branch `feature/02-lista-navigazione`, un commit ciascuno)
1. Dipendenze nel toml e nei due `build.gradle.kts`; `scripts/verifica.sh assembleDebug`.
2. `Theme.kt` ripulito, testi in `strings.xml`.
3. Schermate (`PaintingListScreen` + `PaintingSummary` + Preview, `FakePaintings`, `CameraScreen` + Preview).
4. `navigation/AppNavigation.kt` e `MainActivity` ridotta; `scripts/verifica.sh`.
5. `NavigationTest` al posto dei test d'esempio; prova sull'emulatore.
6. Verifica della release, screenshot, README e concetti.

## Verifica
- `scripts/emulatore.sh && scripts/verifica.sh`, poi `scripts/verifica.sh connectedDebugAndroidTest`.
- Debug, a mano:
  - `installa.sh debug` → `ui.sh` con i 3 titoli → screenshot `lista`;
  - tap su un quadro → screenshot `segnaposto`;
  - rotazione → il segnaposto resta → screenshot `ruotato`;
  - BACK → lista; BACK → app in background, senza crash.
- Morte del processo: HOME, `am kill`, riapertura → di nuovo il segnaposto.
- Release: `verifica.sh assembleRelease && installa.sh release`, stesso percorso.

## Rischi
- **R8 e chiavi**: `NavKeySerializer` usa `Class.forName`. Se la release va in crash, aggiungere in
  `app/src/main/keepRules/rules.keep`:
  `-keep class it.mirkolorusso.paintlapse.navigation.** implements androidx.navigation3.runtime.NavKey { *; }`
- **Plugin serialization**: deve avere la stessa versione di KGP. Non forzare KGP.
- **Back alla radice**: se il back stack si svuota e va in crash, usare
  `onBack = { if (backStack.size > 1) backStack.removeLastOrNull() }`.

## Note per l'unità 03
Aggiungere `lifecycle-viewmodel-navigation3` 2.11.1 con gli `entryDecorators`
`rememberSaveableStateHolderNavEntryDecorator()` e `rememberViewModelStoreNavEntryDecorator()`.
Per `bindToLifecycle` di CameraX usare il `LocalLifecycleOwner` della NavEntry.

## Concetti per il README
Nuovi:
- composable, stato e state hoisting (contro Blade/Livewire);
- Navigation 3 (contro il router Laravel);
- ciclo di vita dell'Activity e rotazione, `remember`/`rememberSaveable` (contro sessione e richiesta PHP);
- kotlinx.serialization, data class e data object (contro DTO e `JsonSerializable`);
- `strings.xml` (contro `lang/` e `__()`);
- test strumentati Compose (contro Dusk).

Esistenti: `gradle-e-version-catalog.md`, `build-debug-release-r8.md`.
