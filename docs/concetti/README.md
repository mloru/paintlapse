# Concetti Kotlin e Android

Un file per concetto, con paragoni PHP/Laravel. Ogni unità linka quelli che usa.

| Concetto | File |
|---|---|
| Gradle, AGP, version catalog, Compose BOM, compileSdk | [gradle-e-version-catalog.md](gradle-e-version-catalog.md) |
| Build type debug/release, R8 | [build-debug-release-r8.md](build-debug-release-r8.md) |
| Firma APK, keystore, alias, apksigner, `adb install -r` | [firma-apk.md](firma-apk.md) |
| Auto Backup e trasferimento tra dispositivi | [backup-android.md](backup-android.md) |
| `applicationId` e chiave definitivi | [applicationid-e-chiave.md](applicationid-e-chiave.md) |
| Composable, stato, state hoisting | [composable-e-stato.md](composable-e-stato.md) |
| Navigation 3 (back stack di chiavi) | [navigation3.md](navigation3.md) |
| Ciclo di vita dell'Activity, rotazione, morte del processo | [activity-e-rotazione.md](activity-e-rotazione.md) |
| kotlinx.serialization, data class/object | [kotlinx-serialization.md](kotlinx-serialization.md) |
| `strings.xml` | [strings-xml.md](strings-xml.md) |
| Test strumentati Compose | [test-strumentati-compose.md](test-strumentati-compose.md) |
| Permessi runtime, `uses-permission`, `uses-feature` | [permessi-runtime.md](permessi-runtime.md) |
| ViewModel, StateFlow, flusso unidirezionale | [viewmodel-e-stateflow.md](viewmodel-e-stateflow.md) |
| Coroutine, cancellazione, `try/finally` | [coroutine-e-cancellazione.md](coroutine-e-cancellazione.md) |
| CameraX: use case, lifecycle, anteprima | [camerax-e-lifecycle.md](camerax-e-lifecycle.md) |
| PackageInstaller, aggiornamento silenzioso, permesso «app sconosciute» | [packageinstaller-e-autoaggiornamento.md](packageinstaller-e-autoaggiornamento.md) |
| BroadcastReceiver, Intent, PendingIntent | [broadcastreceiver-e-pendingintent.md](broadcastreceiver-e-pendingintent.md) |
| Build type `staging`, source set, `BuildConfig` | [build-type-staging.md](build-type-staging.md) |
| Network security config (HTTP in chiaro solo in staging) | [network-security-config.md](network-security-config.md) |
| `Application`, `AppContainer`, DI manuale | [application-e-di-manuale.md](application-e-di-manuale.md) |
| I/O bloccante, `Dispatchers.IO` | [io-bloccante-dispatchers-io.md](io-bloccante-dispatchers-io.md) |
| WorkManager: job periodico, vincoli, backoff, unique work | [workmanager.md](workmanager.md) |
| `SharedPreferences` e `commit()` contro `apply()` | [sharedpreferences.md](sharedpreferences.md) |
| Room: entità, DAO, database, TypeConverter, test in-memory | [room.md](room.md) |
| Migrazioni Room, schema esportato, KSP | [migrazioni-room.md](migrazioni-room.md) |
| `AlertDialog`, campo controllato, `rememberSaveable`, validazione | [dialog-e-stato-form.md](dialog-e-stato-form.md) |
| File privati (`filesDir`, `cacheDir`), scrittura atomica tmp + fsync + rename, `run-as` | [file-privati-e-scrittura-atomica.md](file-privati-e-scrittura-atomica.md) |
| Bitmap e memoria, `ImageDecoder` ridotto, EXIF e orientamento | [bitmap-e-memoria.md](bitmap-e-memoria.md) |
| Camera2 interop, 3A (AF/AE/AWB), richiesta/risposta, richiesto ≠ ottenuto, lock | [camera2-interop-e-3a.md](camera2-interop-e-3a.md) |
| Albero semantico, `contentDescription`/`stateDescription`, TalkBack, uiautomator | [semantica-e-accessibilita.md](semantica-e-accessibilita.md) |
| Ciclo di rilascio: `versionCode` e `versionName`, archivio, `mapping.txt`, tag | [ciclo-di-rilascio.md](ciclo-di-rilascio.md) |
