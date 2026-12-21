# Unità 04 — aggiornamento: manifest, download, SHA-256, installazione

## Cosa e perché
Il motore dell'aggiornamento automatico (feature 0), senza interfaccia definitiva. `UpdateManager.checkAndInstall()`
legge il manifest JSON, confronta le versioni, scarica l'APK nella cache calcolando l'SHA-256, verifica pacchetto,
versione e firma e lo installa con `PackageInstaller`. Ogni fallimento ha un `UpdateError` preciso (la 05 li traduce in
italiano e decide i retry; qui nessun retry). Per provarlo c'è il build type `staging` (copia della release con il manifest
su un server locale) e un'attività di prova, `DebugUpdateActivity`, che esiste solo lì. Nella release l'URL del manifest è
vuoto (`gradle.properties` → `updateManifestUrl`): aggiornamento disattivato finché non c'è il repository dei rilasci. Gradle dà errore se l'URL non è https e avvisa se è vuoto con un task `release`; il futuro `rilascia.sh` deve rifiutare l'URL vuoto.

## Come rivederla
`git log --oneline develop..HEAD`, poi:
1. `gradle/libs.versions.toml`, `app/build.gradle.kts`, `gradle.properties`: json 1.9.0, coroutines 1.9.0, `buildConfig`,
   build type `staging`, `-PversionCode/-PversionName` (solo staging), `UPDATE_MANIFEST_URL`.
2. `src/staging/…`: `network_security_config.xml` (http solo verso 127.0.0.1), manifest, `DebugUpdateActivity`.
3. `update/UpdateManifest.kt`, `UpdatePolicy.kt`, `Hashing.kt` (logica pura) e i test in `src/test/…/update/`.
4. `update/Downloader.kt`: HTTP bloccante in `Dispatchers.IO`, limiti, SHA-256 in streaming, classificazione errori.
5. `update/ApkInspector.kt`, `UpdateInstaller.kt`, `InstallResultReceiver.kt`: sessione, `PendingIntent`, esito.
6. `update/UpdateManager.kt` (il file centrale: l'ordine dei passi e la gestione degli errori) e `UpdateState.kt`.
7. `AppContainer.kt`, `PaintLapseApp.kt`, `AndroidManifest.xml` (permessi, receiver, `android:name`).
8. `scripts/` (vedi sotto) e `scripts/README.md`.

## Verifiche (emulatore API 36, build staging minificata con R8)
- `verifica.sh` (lint + 12 test JVM su manifest/policy/hash), `assembleStaging`, `assembleRelease`, `controlla-dex.sh`: OK.
  APK staging ~3,0 MB (non 1–2 MB come stimato nel piano).
- **Criterio:** `installa.sh staging` (build 1, via adb) → `pubblica-locale.sh 2` → "Controlla": build 2 installata sopra
  la 1; poi 3 sopra 2 e 4 sopra 3, **senza conferma**; `installer` = l'app stessa dopo il primo aggiornamento.
- **Prima installazione (registrato):** senza il permesso `UPDATE_PACKAGES_WITHOUT_USER_ACTION` ogni aggiornamento chiedeva
  conferma: `STATUS_PENDING_USER_ACTION` (-1, `message=null`), dialogo di sistema "Do you want to update this app?"
  (`verifiche/04/conferma-prima-installazione.png`), poi `STATUS_SUCCESS` (0, "INSTALL_SUCCEEDED: Session installed")
  **in un processo nuovo**. Con il permesso: nessuna conferma nemmeno al primo aggiornamento dopo un `adb install`
  (installer null) — sull'emulatore; il CLAUDE.md prevede una conferma: da riverificare sul Pixel e sul Samsung.
- **Rami d'errore** (stato mostrato + riga di log `PaintLapseUpdate`):
  | Prova | Esito |
  |---|---|
  | manifest = versione installata | `UpToDate` |
  | permesso "app sconosciute" non concesso (`appops … default`) | `NeedsPermission`, nessun download |
  | `--sha-errato` | `HASH_MISMATCH` (log con SHA calcolato e atteso), file cancellato |
  | APK ri-firmato con altra chiave (`--firma-diversa`) | `APK_INVALID` "firma diversa da quella dell'app installata" |
  | manifest dichiara 3, APK è 2 (`--code-manifest 3`) | `APK_INVALID` "versionCode dell'APK (2) diverso dal manifest (3)" |
  | conferma annullata ("Cancel") | `ABORTED` (`STATUS_FAILURE_ABORTED`=3, "User rejected permissions"), versione invariata |
  | server spento / reverse rimosso | `NETWORK` "ConnectException" |
  | APK mancante sul server | `NETWORK` "HTTP 404" |
  | manifest senza campi obbligatori | `MANIFEST_INVALID` |
  | manifest da 70 KB | `TOO_LARGE` |
  "versionCode non maggiore" come caso a sé non è raggiungibile: un manifest ≤ installato dà `UpToDate`, e un APK diverso
  dal manifest è già `APK_INVALID` (la regola resta come difesa, coperta dal test JVM).
- **Release** (`installa.sh release`): parte, nessuna riga `PaintLapseUpdate`, nessuna rete, `DebugUpdateActivity` assente.
- Server e `adb reverse` chiusi a fine lavoro; emulatore acceso con la **release** (versionCode 1) installata.
- **Da provare sul Pixel con Mirko:** stesso percorso con `adb reverse` (`pubblica-locale.sh`, `installa.sh staging`,
  `controlla-aggiornamento.sh`); annotare se la prima installazione chiede conferma e, con Auto Blocker sul Samsung,
  quale stato torna (`BLOCKED` o `NeedsPermission`).

## Decisioni prese in autonomia
- **Permesso `UPDATE_PACKAGES_WITHOUT_USER_ACTION` aggiunto** (il piano diceva «solo INTERNET e REQUEST_INSTALL_PACKAGES»):
  senza, `USER_ACTION_NOT_REQUIRED` veniva ignorato e anche il secondo aggiornamento chiedeva conferma, contro il criterio.
  È un permesso normale (concesso all'installazione). Alternativa scartata: accettare la conferma ogni volta.
- **`onInstallResult(status, intent)`** senza il messaggio testuale: il messaggio di stato lo scrive già il receiver nel log.
- **`checkAndInstall` attende l'esito** (`CompletableDeferred`, timeout 120 s → `INSTALL_FAILED`) e torna con
  `NeedsUserAction`/`Failed`/`Installed`; dopo `NeedsUserAction` l'esito definitivo arriva solo da `state`. Scartato: tornare
  subito dopo `commit` (il worker della 05 non saprebbe se è andata bene).
- **`UpdateException(error, …)`** unica eccezione interna col motivo già classificato (rete in lettura = `NETWORK`,
  scrittura = `STORAGE`); `ManifestInvalidException` a parte perché nasce dalla logica pura.
- **`Accept-Encoding: identity`** nelle richieste: `Content-Length` reale, niente gzip trasparente sull'APK.
- **`parseManifest` rifiuta `apkUrl` http con manifest https**, oltre a quanto previsto (difesa in profondità).
- **Script in più:** `controlla-aggiornamento.sh`, e opzioni `--firma-diversa`/`--code-manifest` in `pubblica-locale.sh`
  (per le prove negative); `installa.sh` gestisce anche il downgrade di versionCode (solo emulatore, disinstalla).
- `pubblica-locale.sh` aveva due difetti trovati provando (pid del server sbagliato; `aapt2` + `pipefail` con `grep -m1`):
  corretti in questo branch.

## Per capire e mantenere
Concetti in `docs/concetti/`: [packageinstaller-e-autoaggiornamento](../../concetti/packageinstaller-e-autoaggiornamento.md),
[broadcastreceiver-e-pendingintent](../../concetti/broadcastreceiver-e-pendingintent.md),
[build-type-staging](../../concetti/build-type-staging.md),
[network-security-config](../../concetti/network-security-config.md),
[application-e-di-manuale](../../concetti/application-e-di-manuale.md),
[io-bloccante-dispatchers-io](../../concetti/io-bloccante-dispatchers-io.md); estesi: `kotlinx-serialization`, `firma-apk`,
`applicationid-e-chiave`, `build-debug-release-r8`, `coroutine-e-cancellazione`.

## Strumenti (scripts/README.md)
`pubblica-locale.sh N [--solo-build|--sha-errato|--firma-diversa|--code-manifest M]` / `stop`, `manifest-aggiornamento.sh`,
`versione-app.sh`, `controlla-aggiornamento.sh`, `installa.sh staging`. Ciclo: `pubblica-locale.sh 1 --solo-build` →
`installa.sh staging` → `appops set … REQUEST_INSTALL_PACKAGES allow` → `pubblica-locale.sh 2` → `controlla-aggiornamento.sh`
→ `pubblica-locale.sh stop`.
