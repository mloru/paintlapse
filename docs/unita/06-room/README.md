# Unità 06 — Room: Painting e Session

## Cosa e perché
Il database locale dell'app, schema v1 definitivo per la 1.0: tabelle `painting` e `session`, DAO, `PaintingRepository`,
integrazione in `AppContainer` (`database`, `paintingRepository`, entrambi `lazy`). **Nessuna UI**: la usano le unità 07–10.
Priorità assoluta: i dati di lei non si perdono negli aggiornamenti → schema esportato e versionato (`app/schemas/.../1.json`),
mai migrazioni distruttive, test di migrazione. Room 2.8.5 + KSP 2.3.16 (vedi piano per le alternative scartate).

## Come rivederla
`git log --oneline develop..HEAD`, poi:
1. `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts`: versioni, plugin `ksp` e `androidx.room`, `room { schemaDirectory }`.
2. `data/Painting.kt`, `Session.kt`, `CanvasCorners.kt`, `PaintingStatus.kt`, `Converters.kt`: nomi espliciti, `@Embedded`, FK, indice.
3. `data/PaintingDao.kt`, `SessionDao.kt`, `AppDatabase.kt` (commento-guida sulle regole di migrazione), `PaintingRepository.kt`.
4. `app/schemas/.../1.json` (la fotografia della v1) e `AppContainer.kt`.
5. Test: `src/test/.../ConvertersTest.kt`; `src/androidTest/.../data/` (`DbTestBase`, `PaintingDaoTest`, `SessionDaoTest`, `PaintingRepositoryTest`, `MigrationTest`).
6. `scripts/controlla-schema.sh` (già in `develop`, branch `chore/strumenti-schema`).

## Verifiche (emulatore API 36)
- `verifica.sh assembleDebug lint testDebugUnitTest connectedDebugAndroidTest`: OK; **20 test strumentati** (15 nuovi + 5 esistenti), test JVM OK.
- `assembleRelease`, `controlla-dex.sh`: OK; `AppDatabase_Impl` presente nel dex della release (R8 non l'ha rimossa).
  Release installata e avviata senza crash (la UI non usa ancora il database, quindi Room in release si proverà davvero con la 07).
- WorkManager (che porta Room 2.7.0 transitiva) con Room 2.8.5: build staging (R8) installata, job periodico presente, nessun crash.
- Da provare sul Pixel: nulla di specifico (nessuna UI); il primo uso reale sarà con l'unità 07.

## Da ricordare per le unità successive
- Mai `@Insert(onConflict = REPLACE)` su `Painting` (cancella le sessioni via CASCADE): commento in `PaintingDao`.
- Il futuro `deletePainting` deve cancellare anche `filesDir/paintings/<id>/` dopo la transazione (la CASCADE non tocca i file).

## Decisioni prese in autonomia
- `kotlinx-coroutines-test` **non aggiunta** né nel catalogo (il piano la prevedeva); `room-ktx` tolta (vuota in 2.8.5, `withTransaction` è in `room-runtime`): i test usano `runBlocking`, perché `runTest` e i thread di Room non vanno d'accordo con i timeout. Alternativa: `runTest` con `Dispatchers.Unconfined`/`setQueryExecutor`, più cerimonia.
- `controlla-schema.sh` è agganciato a `verifica.sh` (esce con errore se uno schema committato è modificato).
- `PaintingRepository.addSession` accetta anche `alignedPath`, `alignmentScore`, `note` (opzionali): la 08 salva solo l'originale, la feature 2 li riempirà.
- Nella query `finish`/ordinamento il codice `'IN_CORSO'`/`'FINITO'` è scritto come letterale SQL (stesso valore dei `code` dell'enum, coperto da `ConvertersTest` e dal test di ordinamento).

## Concetti
[room.md](../../concetti/room.md) · [migrazioni-room.md](../../concetti/migrazioni-room.md) · già presenti:
[application-e-di-manuale.md](../../concetti/application-e-di-manuale.md), [coroutine-e-cancellazione.md](../../concetti/coroutine-e-cancellazione.md),
[viewmodel-e-stateflow.md](../../concetti/viewmodel-e-stateflow.md).
