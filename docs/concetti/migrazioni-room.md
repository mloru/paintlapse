# Migrazioni Room e schema esportato

Il database è sul telefono di lei e non c'è un server da cui ricostruirlo: **una migrazione sbagliata = quadri persi**.
Paragone PHP: `php artisan migrate`, ma senza `migrate:fresh` e senza staging.

## Come funziona
- Ogni versione dello schema è un numero (`@Database(version = N)`). Alla compilazione Room scrive `app/schemas/.../N.json`
  (tabelle, colonne, indici, hash): **si committa e non si modifica mai più**. È la "fotografia" della versione N,
  indispensabile per generare e provare la migrazione N → N+1.
- All'apertura Room confronta la versione del file `.db` con quella del codice: se è più vecchia esegue la migrazione,
  se manca **lancia un'eccezione** (e così deve essere).
- **Mai `fallbackToDestructiveMigration`**: cancellerebbe tutto in silenzio. Meglio un crash che si vede in un test.

## Come si cambia lo schema (quando servirà)
1. Modifica entità e alza `version` a N+1.
2. Aggiungi `autoMigrations = [AutoMigration(from = N, to = N+1)]` (aggiunta di colonne/tabelle: Room si arrangia;
   rinomine/cancellazioni richiedono una `spec`). Se non basta: `Migration` scritta a mano con SQL.
3. Compila: nasce `N+1.json` → committalo. `scripts/controlla-schema.sh` (anche dentro `verifica.sh`) segnala un json
   modificato, uno nuovo non tracciato, o una versione senza json.
4. Scrivi il test in `MigrationTest`: `createDatabase(NAME, N)`, righe con SQL grezzo, `runMigrationsAndValidate(NAME, N+1, true)`,
   e aggiungi a `IDENTITY_HASH` l'hash di `N+1.json`.
   Chi fa fallire un'entità cambiata senza alzare la versione è `identityHashCongelatoPerVersione`: confronta l'hash congelato
   a mano con quello in `room_master_table`. `createDatabase(NAME, 1)` da solo non basta: legge `1.json`, che la build riscrive.

## KSP
Room genera codice (`AppDatabase_Impl`, i DAO concreti) con **KSP** (Kotlin Symbol Processing): legge le annotazioni durante
la build e scrive classi Kotlin/Java. Paragone: le annotazioni Doctrine, o i proxy generati da Symfony, ma a build time.
Il vecchio `kapt` non funziona con il Kotlin integrato di AGP 9. Il plugin Gradle `androidx.room` imposta da solo
la cartella degli schemi (`room { schemaDirectory(...) }`) e li passa ai test strumentati come assets.
