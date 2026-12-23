# Unità 04 — aggiornamento: manifest, download, SHA-256, installazione

## Obiettivo
Motore di aggiornamento senza UI definitiva: legge il manifest JSON, scarica l'APK nella cache,
verifica SHA-256, pacchetto, versione e firma, lo installa con `PackageInstaller`. Innesco provvisorio
solo nel build type `staging`. Criterio: sull'emulatore la build 2 servita in locale si installa sopra
la build 1 (al più una conferma), la 3 sopra la 2 senza intervento. La 05 aggiunge avvio, worker e messaggi.

## Decisioni (versioni verificate il 2026-12-21 su Maven Central)
- **`kotlinx-serialization-json` 1.9.0** con lo stesso `version.ref` del core: la 1.10+ vuole Kotlin 2.3,
  il progetto compila con 2.2. `Json { ignoreUnknownKeys = true }`: campi futuri non rompono le build vecchie.
  `kotlinx-coroutines-android` 1.9.0 esplicita (già risolta, ora usata direttamente). Scartato: parser a mano.
- **Manifest** `{versionCode: Long, versionName, apkUrl, sha256, notes}`. Validazione in `parseManifest(text, manifestUrl)`:
  versionCode > 0, sha256 = 64 esadecimali (normalizzato minuscolo), `apkUrl` http/https risolto con
  `URI.resolve` rispetto al manifest (relativo in locale, assoluto su GitHub). Errore → `MANIFEST_INVALID`.
- **HTTP: `HttpURLConnection`** (nessuna dipendenza; segue i redirect https→https di GitHub). Timeout
  connect 15 s, read 30 s; manifest max 64 KiB; APK max 150 MiB (`Content-Length` e conteggio in lettura);
  `ensureActive()` a ogni blocco, `disconnect()` in `finally`. Tutto in `Dispatchers.IO`. Scartati: OkHttp/Ktor.
- **URL del manifest** in `BuildConfig.UPDATE_MANIFEST_URL` (`buildFeatures.buildConfig = true`).
  Release: proprietà `updateManifestUrl` in `gradle.properties`, vuota finché non c'è il repo (vuota =
  aggiornamento disattivato, stato `Disabled`). Proposta per il repo: manifest a
  `github.com/<owner>/<repo>/releases/latest/download/update.json` (URL fisso, niente cache di raw),
  APK come asset `releases/download/vN/paintlapse-N.apk`. Scartato: raw.githubusercontent (cache ~5 min).
- **Build type `staging`** = `initWith(release)` (R8 + firma di release, non debuggable, stesso
  `applicationId`), URL `http://127.0.0.1:8000/update.json` raggiunto con `adb reverse tcp:8000 tcp:8000`
  (stesso URL su emulatore e Pixel; scartato 10.0.2.2, solo emulatore). `-PversionCode`/`-PversionName`
  applicati **solo a staging** con `androidComponents.onVariants` (output `versionCode`/`versionName`):
  la release resta legata a `defaultConfig`. Scartata: proprietà -P globale (rischio su una release vera).
- **Cleartext solo in staging**: `src/staging/res/xml/network_security_config.xml` (domain-config
  `127.0.0.1`) + `src/staging/AndroidManifest.xml` che lo aggancia. Release: https obbligatorio (default).
- **Verifica dell'APK prima della sessione** (`ApkInspector`): `getPackageArchiveInfo(path,
  PackageInfoFlags.of(GET_SIGNING_CERTIFICATES))` → stesso `packageName`, `longVersionCode` > installato
  e = manifest, insiemi di SHA-256 di `signingInfo.apkContentsSigners` uguali a quelli installati. Il
  confronto è una funzione pura su stringhe/numeri. SHA-256 calcolato in streaming durante il download
  (`MessageDigest`), file `.part` rinominato solo se coincide; altrimenti cancellato (`HASH_MISMATCH`).
- **Installazione** (`UpdateInstaller`): abbandona le `mySessions` rimaste; `SessionParams(MODE_FULL_INSTALL)`
  con `setAppPackageName`, `setSize`, `setRequireUserAction(USER_ACTION_NOT_REQUIRED)`; `openWrite` +
  `fsync` + `commit` con `PendingIntent.getBroadcast` esplicito verso `InstallResultReceiver`
  (non esportato, `FLAG_MUTABLE`: il sistema aggiunge gli extra); `abandonSession` su eccezione.
  Prima del download `canRequestPackageInstalls()`: se false → `NeedsPermission` (niente download inutile).
  Scartati: `setRequestUpdateOwnership` (non serve, complica gli `adb install` d'emergenza);
  `commitSessionAfterInstallConstraintsAreMet` (installare a app chiusa) → valutarlo nella 05.
- **Stati** (`UpdateState`, sealed): `Disabled, Idle, Checking, UpToDate, Downloading(%), Installing,
  NeedsPermission, NeedsUserAction(intent), Failed(error, versionCode), Installed`. `UpdateError` enum
  (`NETWORK, MANIFEST_INVALID, TOO_LARGE, HASH_MISMATCH, APK_INVALID, STORAGE, ABORTED, BLOCKED,
  INCOMPATIBLE, CONFLICT, INSTALL_FAILED`) con `retryable` (solo `NETWORK`): la 05 ci mappa i testi italiani
  e decide i retry del worker. Mappa `STATUS_*` → errore pura; lo `STATUS_MESSAGE` va nel log.
  Nessun retry in questa unità.
- **`UpdateManager.checkAndInstall(): UpdateState`** sospesa, indipendente dal chiamante (attività
  staging ora; avvio e `CoroutineWorker` nella 05), `Mutex` contro esecuzioni parallele, `StateFlow<UpdateState>`
  per la UI della 05; svuota `cacheDir/update/` a ogni giro. Log con tag `PaintLapseUpdate` (solo logcat).
- **DI manuale**: `PaintLapseApp : Application` con `AppContainer` (`updateManager`); il receiver lo
  raggiunge da `applicationContext`. Servirà anche a Room (06). Scartati: `object` globali.
- **Innesco provvisorio**: `src/staging/.../update/DebugUpdateActivity` (esportata, solo staging):
  testo dello stato, "Controlla", "Apri impostazioni" (`ACTION_MANAGE_UNKNOWN_APP_SOURCES`); con
  `NeedsUserAction` lancia l'intent di conferma (attività in primo piano: niente blocco BAL).
  Avvio: `adb shell am start -n it.mirkolorusso.paintlapse/.update.DebugUpdateActivity`. Scartato: broadcast adb (limite ~10 s).
- **Permessi**: solo `INTERNET` e `REQUEST_INSTALL_PACKAGES`. Il successo raramente arriva al vecchio
  processo (l'aggiornamento lo uccide): la prova è il `versionCode` installato.

## Passi (un commit ciascuno)
1. Toml + `build.gradle.kts`: json, coroutines, `buildConfig`, `staging`, override -P, `updateManifestUrl`;
   sorgenti staging (manifest, network config); `installa.sh` accetta `staging`. `verifica.sh assembleStaging`.
2. Logica pura `update/{UpdateManifest,UpdatePolicy,Hashing}.kt` + test JVM (`app/src/test/.../update/`).
3. `Downloader`, `ApkInspector`, `UpdateInstaller`, `InstallResultReceiver`, `UpdateState`, `UpdateManager`,
   `PaintLapseApp`/`AppContainer`, permessi nel manifest. `verifica.sh`.
4. `DebugUpdateActivity` + script `manifest-aggiornamento.sh`, `pubblica-locale.sh`, `versione-app.sh`.
5. Prove sull'emulatore, screenshot, README, concetti.

## File toccati
`gradle/libs.versions.toml`, `gradle.properties`, `app/build.gradle.kts`, `src/main/AndroidManifest.xml`,
`PaintLapseApp.kt`, `update/*.kt`, `src/staging/{AndroidManifest.xml,res/xml/network_security_config.xml,java/.../update/DebugUpdateActivity.kt}`,
`src/test/.../update/*Test.kt`, `scripts/{installa,manifest-aggiornamento,pubblica-locale,versione-app}.sh`, `scripts/README.md`.

## Verifica (emulatore; screenshot `screenshot.sh 04 <nome>`)
- `verifica.sh` (test JVM), `verifica.sh assembleStaging assembleRelease`, `controlla-dex.sh` su
  staging e release; APK staging ~1–2 MB (R8 attivo).
- `pubblica-locale.sh 1 --solo-build` → `installa.sh staging` (via adb, come la prima installazione reale);
  `pubblica-locale.sh 2`; attività debug → `NeedsPermission` → `adb shell appops set <pkg> REQUEST_INSTALL_PACKAGES allow`
  → "Controlla" → eventuale conferma (`tocca.sh`) → `versione-app.sh` = 2, installer = l'app stessa.
- `pubblica-locale.sh 3` → "Controlla" → 3 installata **senza** conferma.
- Negativi: stessa versione → `UpToDate`; `--sha-errato` → `HASH_MISMATCH`; APK debug (firma diversa)
  → `APK_INVALID`; server spento → `NETWORK`; conferma annullata → `ABORTED`. Ogni caso dal logcat.
- Release: avvio normale (URL vuoto → nessuna rete). Fine prove: disinstallare (versionCode staging > release).
- Pixel con Mirko: stesso percorso con `adb reverse`.

## Rischi
- La prima conferma potrebbe non comparire (l'app che aggiorna sé stessa è ammessa): annotare cosa succede.
- Auto Blocker Samsung non è provabile: lo stato/codice reale va registrato sul telefono (`BLOCKED` o `NeedsPermission`?).
- `domain` con IP letterale nel network config: se non basta, `base-config` cleartext nel solo staging.
- R8 con `@Serializable`: le regole sono nella libreria; la prova vera è lo staging minificato.
- Staging e release condividono id e firma: un staging con versionCode alto blocca la release (downgrade).

## Concetti per il README
Nuovi: PackageInstaller e auto-aggiornamento; BroadcastReceiver e PendingIntent; build type staging,
`BuildConfig`, source set; network security config; Application e DI manuale (contro il service container
di Laravel); I/O bloccante in `Dispatchers.IO`. Esistenti da estendere: `kotlinx-serialization` (Json),
`firma-apk`, `applicationid-e-chiave`, `build-debug-release-r8`, `coroutine-e-cancellazione`.

## Strumenti proposti
- `scripts/manifest-aggiornamento.sh <apk> <apkUrl> [note]`: versionCode/versionName da `aapt2 dump badging`,
  sha256, JSON con `python3 -I` (quoting sicuro). Base comune per locale e rilascio reale.
- `scripts/pubblica-locale.sh N [--sha-errato|--solo-build|stop]`: `assembleStaging -PversionCode=N`, copia
  in `verifiche/aggiornamento/`, manifest, `http.server` su 127.0.0.1:8000 in background (pid file), `adb reverse`.
- `scripts/versione-app.sh`: versionCode, versionName, installer, appop `REQUEST_INSTALL_PACKAGES`.
- Futuro `scripts/rilascia.sh N` (non in questa unità): **rifiuta se `updateManifestUrl` è vuoto o non https** (Gradle lo segnala già), working tree pulita, versionCode in `defaultConfig` = N,
  `assembleRelease`, `controlla-dex.sh`, copia APK + `mapping.txt` + sha in `~/paintlapse-rilasci/N/`
  (fuori dal repo), manifest con URL assoluto, stampa il comando `gh release create` per Mirko.
