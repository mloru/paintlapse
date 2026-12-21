# Unità 02b — compileSdk 37.1 e BOM Compose 2026.12.00

## Cosa e perché
Hai installato la piattaforma Android 37.1, quindi si toglie il ripiego dell'unità 01: `compileSdk`
passa a 37.1 e il BOM di Compose da 2026.09.00 a 2026.12.00 (Compose 1.13 richiede 37.1).
`targetSdk` resta 37, `minSdk` 36. Nessuna modifica al codice dell'app.

## Come rivederla
```
git diff develop...HEAD --stat
git diff develop...HEAD -- app/build.gradle.kts gradle/libs.versions.toml
```
- `app/build.gradle.kts`: `release(37) { minorApiLevel = 1 }` (sintassi AGP 9 per le minor release).
- `gradle/libs.versions.toml`: `composeBom`.
- Docs: nota "superata" in `docs/unita/01-build/README.md`; sezione nuova in
  `docs/concetti/gradle-e-version-catalog.md`.

## Verifiche (emulatore API 36)
- `scripts/verifica.sh` (assembleDebug, lint, unit test): OK dopo ogni modifica.
- `scripts/verifica.sh connectedDebugAndroidTest`: OK (1 test).
- `assembleRelease` OK, `controlla-dex.sh` OK, `installa.sh release` OK senza crash.
- Percorso lista → segnaposto → rotazione → riavvio processo → BACK: OK, nessun crash nel log.
- Da provare sul Pixel: nulla di specifico (nessun cambio funzionale).

## Decisioni prese in autonomia
Nessuna divergenza dal piano. Altre librerie non toccate: il nuovo BOM non lo ha richiesto.
- **Deprecazione Material 3 1.5:** `ListItem(headlineContent = …)` è deprecato ("usa l'overload dove
  `headlineContent` è ora la lambda finale `content`"). Corretto in `PaintingListScreen.kt` con
  `ListItem(onClick = …, supportingContent = …) { Text(titolo) }`; il click è ora un parametro
  (niente più `Modifier.clickable`). Il compilatore Kotlin non mostra più avvisi `w:`.

## Concetti
- [Gradle, AGP, version catalog, BOM, compileSdk](../../concetti/gradle-e-version-catalog.md)
