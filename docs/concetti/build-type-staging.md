# Build type `staging`, `BuildConfig`, source set

## Build type
`debug` e `release` sono build type; ne puoi aggiungere. `staging` (in `app/build.gradle.kts`) è `initWith(release)`:
stessa firma di release, stesso R8, stesso `applicationId`, non debuggable. Differisce solo per ciò che aggiungiamo:
URL del manifest su `http://127.0.0.1:8000` e, in `src/staging/`, l'attività di prova. Serve a provare l'aggiornamento
**sul codice minificato e firmato come la release**. Paragone PHP: un ambiente `APP_ENV=staging` con `.env` proprio.

## Source set
Ogni build type ha una cartella `src/<tipo>/` che si **somma** a `src/main/`: file Kotlin, risorse e manifest in
`src/staging/` esistono solo in quella build (il manifest viene fuso con quello principale). Per questo la release non
contiene né `DebugUpdateActivity` né il permesso di traffico in chiaro. Paragone: una cartella `app/Console/` caricata solo in CLI.

## `BuildConfig`
Con `buildFeatures { buildConfig = true }` AGP genera `BuildConfig.UPDATE_MANIFEST_URL`, costante diversa per build type
(`buildConfigField`). Il valore della release viene da `gradle.properties` (`updateManifestUrl`, vuoto = aggiornamento
disattivato). Paragone: `config('app.update_url')` risolto a build time.

## `-PversionCode=N`
`androidComponents.onVariants` imposta `versionCode`/`versionName` dalla riga di comando **per staging e release,
mai per debug**: `scripts/pubblica-locale.sh N` produce build 1, 2, 3 senza toccare i sorgenti, e
`scripts/rilascia.sh` fa lo stesso per la release vera (vedi [ciclo-di-rilascio.md](ciclo-di-rilascio.md)).
Senza `-P` valgono i default di `defaultConfig`: chi compila a mano la release non cambia nulla.

## Attenzione
Staging e release hanno lo stesso id e la stessa firma: un staging con `versionCode` alto impedisce di installare la
release (downgrade). `scripts/installa.sh` lo gestisce solo sull'emulatore, disinstallando.
