# Unità 06 — Room: Painting e Session

## Obiettivo
Database locale con lo schema v1 definitivo per la 1.0 (unità 07–10 senza migrazioni), DAO, repository sottile,
integrazione in `AppContainer`. Niente UI. Criterio: test DAO, repository e migrazione verdi sull'emulatore; schema
`1.json` versionato. I dati di lei non devono mai andare persi negli aggiornamenti.

## Decisioni (versioni verificate il 2026-12-21 su maven.google.com e repo1.maven.org)
- **Room 2.8.5** (`androidx.room`, stabile 09/2026; stdlib 2.1.20, coroutines 1.8.1: compatibili). WorkManager porta
  room-runtime 2.7.0 → Gradle risolve tutto a 2.8.5, una sola Room nell'APK. Scartata Room 3.0.3 (`androidx.room3`):
  pensata per KMP, stabile da 6 mesi con fix di deadlock recenti, e affiancherebbe una seconda Room a quella di
  WorkManager. Passare a Room 3 in futuro non tocca il file SQLite.
- **KSP 2.3.16** (`com.google.devtools.ksp`; dalla 2.3 non è più legata alla versione di Kotlin): richiede KGP ≥ 2.2.10
  e Gradle ≥ 8.13 (nostri: 2.2.10, 9.6.0); include i fix per il Kotlin integrato di AGP 9 (2.3.10, 2.3.16). Scartato kapt
  (incompatibile con il Kotlin integrato).
- **Plugin Gradle `androidx.room` 2.8.5** con `room { schemaDirectory("$projectDir/schemas") }`: schema esportato in
  `app/schemas/<classe db>/1.json`, **versionato in git**. Scartato l'argomento KSP `room.schemaLocation` (non cacheabile).
- **Mai `fallbackToDestructiveMigration*`**: una migrazione mancante deve far crashare, non cancellare i dati. Strategia
  futura: `@Database(version = N, autoMigrations = [AutoMigration(from, to, spec?)])`; `Migration` scritta a mano solo
  se l'AutoMigration non basta (es. split di colonne). Lo schema `N.json` già committato non si modifica mai.
- **Nomi stabili:** `@Entity(tableName = …)` e `@ColumnInfo(name = …)` espliciti in snake_case: rinominare una
  proprietà Kotlin non cambia lo schema. Scartati i nomi derivati (un rename = migrazione).
- **Istanti:** `java.time.Instant` ↔ `Long` epoch millis UTC (`@TypeConverter`). Scartati stringhe ISO e `kotlin.time.Instant`.
- **Enum come stringhe stabili:** `enum class PaintingStatus(val code: String) { IN_PROGRESS("IN_CORSO"), FINISHED("FINITO") }`
  con converter esplicito su `code` (sconosciuto → eccezione). Scartato il converter automatico (usa `name`: un rename rompe i dati).
- **Angoli della tela:** `@Embedded(prefix = "corner_") val corners: CanvasCorners?` con 8 colonne `REAL` nullable
  (`tl_x, tl_y, tr_x, …`), coordinate **normalizzate 0..1** rispetto alla foto di riferimento (sopravvivono al
  ridimensionamento). Scartato JSON in una colonna: opaco a SQL, formato da versionare a parte.
- **`painting`**: `id` (PK autoincrement), `title`, `started_at`, `finished_at` (null), `status`, `reference_photo_path`
  (**nullable**: il quadro nasce nell'unità 07 prima del primo scatto dell'08), `corner_*` (null fino alla feature 2).
  `status` tenuto come da CLAUDE.md; coerenza con `finished_at` garantita dal repository (un solo `UPDATE` che li imposta
  insieme). Scartato derivare lo stato da `finished_at` (CLAUDE.md lo elenca).
- **`session`**: `id`, `painting_id` (FK → `painting.id` **ON DELETE CASCADE**), `taken_at`, `original_path`,
  `aligned_path` (null), `alignment_score` (`REAL` null), `note` (null), `ae_locked` e `awb_locked` (`INTEGER` 0/1 NOT NULL).
  Indice composto `(painting_id, taken_at)`: copre la FK e l'ordinamento. Il ramo (feature 1) è derivato:
  normalizzazione necessaria se `!(aeLocked && awbLocked)` (funzione di estensione, non colonna). Scartato un enum
  `LOCKED|NORMALIZE`: due booleani dicono anche il caso parziale (es. AE sì, AWB no), utile per diagnosticare l'A25.
- **Path relativi a `filesDir`** (es. `paintings/12/sessions/34.jpg`; scartati gli assoluti, fragili). `File(filesDir, path)` nell'08.
- **DAO:** `Flow` per letture osservate, `suspend` per scritture e letture puntuali. Solo le query che servono alle
  07–10 (lista, quadro per id, sessioni di un quadro, ultima sessione, inserimenti, `finish`): le query non cambiano lo
  schema, se ne aggiungono senza migrazioni. Ordinamento lista: in corso prima, poi `started_at` desc.
- **Repository** `PaintingRepository(db, clock: java.time.Clock)`: entità usate come modello (scartato un layer di
  mapping: app piccola). `addSession(...)` in `db.withTransaction { }`: inserisce la sessione e, se il quadro non ha
  ancora `reference_photo_path`, la imposta (il primo scatto è la tela vuota).
- **`AppContainer`:** `val database by lazy { AppDatabase.build(appContext) }` e `val paintingRepository by lazy {…}`.
  `AppDatabase.build(context, name = "paintlapse.db")` è l'unico punto di configurazione, riusato dal test di migrazione.
  Driver di default (SQLite di sistema). Scartato `BundledSQLiteDriver` (libreria nativa in più, nessun beneficio qui).

## Passi (uno per commit)
1. Version catalog e Gradle: `room = "2.8.5"`, `ksp = "2.3.16"`; librerie `room-runtime`, `room-ktx`, `room-compiler`,
   `room-testing`, `kotlinx-coroutines-test` (1.9.0); plugin `ksp` e `room` (`apply false` nella root, applicati in app);
   `room { schemaDirectory(...) }`; assets `androidTest` ← `schemas/` se il plugin non lo fa già. Build verde.
2. Entità, converter, `CanvasCorners`, `PaintingStatus`, DAO, `AppDatabase` (v1, `exportSchema = true`,
   `autoMigrations = []` con commento-guida) in `data/`; generato e committato `app/schemas/.../1.json`.
3. `PaintingRepository` + `AppContainer`.
4. Test: JVM (`src/test`) sui converter e sui codici stabili degli enum (stringhe attese scritte nel test); strumentati
   (`src/androidTest/.../data/`) DAO in-memory (round-trip campi nullable e angoli, Flow che riemette dopo
   insert/update, ordinamento, FK violata → `SQLiteConstraintException`, cascade), repository (primo scatto = riferimento,
   il secondo non lo sovrascrive; `finish` imposta stato e data), migrazione (vedi Verifica).
5. Concetti e README dell'unità.

## File toccati
`gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts`, `app/schemas/**`,
`app/src/main/java/it/mirkolorusso/paintlapse/data/{Painting,Session,CanvasCorners,PaintingStatus,Converters,PaintingDao,SessionDao,AppDatabase,PaintingRepository}.kt`,
`AppContainer.kt`, `app/src/test/.../data/ConvertersTest.kt`, `app/src/androidTest/.../data/{PaintingDaoTest,SessionDaoTest,PaintingRepositoryTest,MigrationTest}.kt`,
`docs/concetti/*`, `docs/unita/06-room/README.md`.

## Verifica
- `scripts/emulatore.sh && scripts/verifica.sh assembleDebug assembleRelease lint testDebugUnitTest connectedDebugAndroidTest`
  (anche i test strumentati esistenti devono restare verdi), poi `scripts/controlla-dex.sh`.
- **MigrationTest** (`MigrationTestHelper`, db su file): `createDatabase(name, 1)` dal `1.json`, righe inserite con SQL
  grezzo, chiusura; riapertura con `AppDatabase.build(...)` e lettura via DAO → dati intatti, hash di schema coerente.
  Commento-modello per la v2: `createDatabase(1)` → `runMigrationsAndValidate(name, 2, true)`. Fallisce se qualcuno
  cambia un'entità senza alzare la versione.
- WorkManager su Room 2.8.5: `scripts/installa.sh debug && scripts/worker-aggiornamento.sh stato` (job presente, niente crash).

## Rischi
- KSP + Kotlin integrato AGP 9: errori con `@Parcelize` sulle entità (ksp#3053) → non usarlo. Se il plugin Room non regge il
  DSL di AGP 9: ripiego su `ksp { arg("room.schemaLocation", …) }` e `sourceSets` a mano (annotarlo nel README).
- R8: `AppDatabase_Impl` è istanziata per riflessione (coperta dalle regole consumer di Room); prova vera in release con la 07.
- Backup disattivato (01): il db esiste solo sul telefono di lei (idea futura export/import). Un `1.json` fuori da git
  rende impossibile l'AutoMigration verso la v2.

## Concetti per il README
Nuovi: Room (entità/DAO/database contro Eloquent, query builder e migrazioni Laravel), migrazioni e schema esportato
(AutoMigration contro `php artisan migrate`, perché niente distruttivo), TypeConverter, KSP (generazione di codice
contro proxy/annotazioni Doctrine), Flow da Room (query osservabili), repository pattern, test strumentati con db
in-memory. Già presenti: `application-e-di-manuale.md`, `coroutine-e-cancellazione.md`, `io-bloccante-dispatchers-io.md`,
`gradle-e-version-catalog.md`, `viewmodel-e-stateflow.md` (StateFlow).

## Strumenti proposti
- `scripts/controlla-schema.sh` (anche dentro `verifica.sh`): errore se un `app/schemas/**/N.json` già committato è
  modificato, avviso se ce n'è uno nuovo non tracciato ("committalo"), errore se la versione di `@Database` non ha il suo json.
