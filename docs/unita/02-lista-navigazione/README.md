# Unità 02 — lista dei quadri finta + navigazione

## Cosa e perché
Il "Hello Android" del wizard è sostituito da una lista di 3 quadri finti. Il tap su un quadro apre
un segnaposto della fotocamera (con l'id); il gesto indietro torna alla lista. La navigazione usa
Navigation 3 e sopravvive a rotazione e morte del processo, anche in release con R8. Le schermate
non conoscono la navigazione (ricevono callback). Serve da scheletro per la CameraX dell'unità 03.

## Come rivederla
`git log --oneline develop..HEAD` (un commit per passo), poi in quest'ordine:
1. `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts`: nuove dipendenze e plugin.
2. `ui/paintings/FakePaintings.kt` e `PaintingListScreen.kt`: schermata stateless (`paintings`, `onPaintingClick`).
3. `ui/camera/CameraScreen.kt`: segnaposto.
4. `navigation/AppNavigation.kt`: le due chiavi, il back stack e `NavDisplay`. È l'unico file che "sa" della navigazione.
5. `MainActivity.kt`: ridotta a tema + `AppNavigation()`.
6. `androidTest/.../NavigationTest.kt`; `res/values/strings.xml`; `keepRules/rules.keep` (ora solo commenti).

## Verifiche
- `scripts/verifica.sh` (assembleDebug, lint, test unitari): OK. Non ci sono più test unitari (solo gli esempi, rimossi).
- `connectedDebugAndroidTest` sull'emulatore: `NavigationTest` 1/1 passato.
- Debug a mano (emulatore): lista con i 3 titoli; tap → segnaposto "quadro 2"; rotazione → resta;
  `riavvia-processo.sh` (ora verifica che il PID sparisca davvero) → resta il segnaposto; BACK → lista; BACK → esce senza crash.
- Release: stesso percorso, OK (`controlla-dex.sh`: dex OK; morte del processo verificata con PID sparito). Screenshot in `verifiche/02/` (fuori da git).
- Da provare sul Pixel con Mirko: nulla di specifico; la navigazione è identica.

## Decisioni prese in autonomia
- **R8 senza `packageScope`** (`optimization { enable = true }`) e nessuna regola keep: con `packageScope`
  la release crashava (`IllegalAccessError`, bug della compilazione parziale). È la configurazione standard;
  R8 rinomina anche il codice dell'app, quindi `mapping.txt` va conservato per ogni release. Mirko può
  ribaltare la scelta (servirebbero `scripts/controlla-dex.sh` e regole allargate). Vedi concetto R8.
- `TopAppBar` richiede ancora `@OptIn(ExperimentalMaterial3Api::class)` (API Material 3 sperimentale).
- Il test usa `createAndroidComposeRule<MainActivity>` e `pressBack()` di Espresso (già nelle dipendenze).
- Dichiarato `kotlinx-serialization-core` 1.9.0 come da piano.

## Concetti
[composable-e-stato](../../concetti/composable-e-stato.md) · [navigation3](../../concetti/navigation3.md) ·
[activity-e-rotazione](../../concetti/activity-e-rotazione.md) · [kotlinx-serialization](../../concetti/kotlinx-serialization.md) ·
[strings-xml](../../concetti/strings-xml.md) · [test-strumentati-compose](../../concetti/test-strumentati-compose.md) ·
[build-debug-release-r8](../../concetti/build-debug-release-r8.md)
