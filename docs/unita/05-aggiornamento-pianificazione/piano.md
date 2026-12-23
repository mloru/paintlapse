# Unità 05 — aggiornamento: controllo all'avvio e giornaliero, errori in italiano

## Obiettivo
Agganciare `UpdateManager` (04) all'app: controllo a ogni apertura, worker giornaliero solo su rete non a consumo,
esiti persistiti e mostrati in italiano, senza notifiche né insistenza. Criterio: worker pianificato con vincolo
UNMETERED; ogni errore ha il suo testo; niente retry infiniti.

## Decisioni (versioni verificate il 2026-12-21 su maven.google.com)
- **`androidx.work:work-runtime` 2.12.0** (stabile; contiene `CoroutineWorker`, il `-ktx` 2.12 è vuoto). Vuole
  compileSdk ≥ 35, AGP ≥ 8.6, coroutines 1.9.0 (= nostre); porta room-runtime 2.7.0 (la 06 la alzerà). Scartata 2.11.x.
- **Permessi del merge:** tenuti WAKE_LOCK, ACCESS_NETWORK_STATE, RECEIVE_BOOT_COMPLETED (job dopo il riavvio);
  FOREGROUND_SERVICE tolto con `tools:node="remove"` (nessun worker in primo piano). Scartato: tenerli tutti.
- **Installazione differita:** `commitSessionAfterInstallConstraintsAreMet` con
  `InstallConstraints.Builder().setAppNotForegroundRequired()`, timeout 24 h: l'app non si chiude mai mentre lei la
  usa. `enum InstallTiming { NOW, WHEN_APP_CLOSED, WHEN_APP_CLOSED_ELSE_NOW }` (default `NOW`). Se non siamo
  «installer of record» (primo aggiornamento dopo `adb install`) può dare `SecurityException`: con `WHEN_APP_CLOSED`
  si abbandona la sessione → `ReadyToInstall(vc)`; con `…_ELSE_NOW` (worker) si fa `commit` normale (criterio
  feature 0). In differita non si attende l'esito: → `Scheduled(vc)`; l'esito tardivo lo applica già
  `InstallWaiter.deliver`. `STATUS_FAILURE_TIMEOUT` → `UpdateError.TIMEOUT(retryable = true)`. Scartati: commit
  immediato (l'app sparisce sotto le mani), controllo manuale del primo piano (corsa con l'utente).
- **Persistenza: `SharedPreferences`** `update_state` (esito, errore, versionCode, istante, chiave chiusa dall'utente,
  ultimo versionCode avviato), scritte con `commit()` (l'esito può arrivare al receiver in un processo che muore).
  Unico punto di scrittura: callback `onOutcome(UpdateState)` di `UpdateManager`, chiamato in `finish()` e in
  `onInstallResult` applicato. Scartato DataStore (dipendenza e Flow per 6 valori).
- **`UpdateCoordinator`** in `AppContainer`: scope `SupervisorJob() + Dispatchers.Default`, store, `StateFlow` del
  record, `schedule()`, `checkOnStart()`, `runFromWorker(attempt)`, `installNow()`. URL vuoto (release): `cancelUniqueWork`.
- **Avvio:** `MainActivity.onCreate` con `savedInstanceState == null` → `checkOnStart()` nello scope applicativo
  (rotazione innocua, UI mai bloccata), `WHEN_APP_CLOSED`, su qualsiasi rete (CLAUDE.md lega «non a consumo» al
  worker; APK ~3 MB, raro). Scartato `Application.onCreate`: gira anche per worker e receiver. A `ON_RESUME`, se
  l'esito era `NeedsPermission` e ora il permesso c'è → nuovo controllo.
- **Worker** `UpdateWorker : CoroutineWorker`, periodico 24 h, vincoli UNMETERED + batteria e spazio non bassi,
  `enqueueUniquePeriodicWork(…, UPDATE, …)` in `PaintLapseApp.onCreate` (KEEP ignorerebbe modifiche future;
  CANCEL_AND_REENQUEUE azzererebbe il periodo a ogni avvio). Backoff EXPONENTIAL 30 min. `WHEN_APP_CLOSED_ELSE_NOW`.
  `retry()` solo se errore `retryable` e `runAttemptCount < 2`, altrimenti `success()`; mai `failure()`.
- **Regole pure** `UpdateRules.kt`: `workerDecision`; `isBusy` (stato transitorio = altro giro: non si registra);
  `shouldAutoCheck` (no se `Scheduled`/`ReadyToInstall`/`NeedsUserAction` < 24 h: niente download a ogni apertura);
  `skipVersion`: i trigger automatici passano a `checkAndInstall(timing, skipVersionCode)` la versione già fallita
  con errore non `retryable`; se il manifest dice ancora quella, niente download (`Idle`). I pulsanti manuali non
  saltano. `Installing` dopo cancellazione (nota 05): lasciato, la UI non lo usa e il mutex è libero.
- **UI:** banner in fondo alla lista (`bottomBar`), nessun dialog nostro (solo quello di sistema). Menu ⋮ →
  «Aggiornamenti» (`UpdateScreen`, NavKey `Updates`): versione installata (da `PackageManager`: in staging
  `BuildConfig` non vede gli override), ultimo controllo, testo dell'esito, «Controlla ora», pulsante d'azione: gli
  esiti restano consultabili. Banner chiuso («Ho capito») non riappare finché la chiave esito+errore+vc non cambia.
  Mappatura pura `updateMessage(record, isSamsung)` → `@StringRes`, argomenti, azione, banner sì/no; `UpdateViewModel`.

  | Esito | Banner e testo | Azione |
  |---|---|---|
  | `NeedsPermission` | serve «Installa app sconosciute» → «Consenti da questa origine» | Apri impostazioni (`ACTION_MANAGE_UNKNOWN_APP_SOURCES`) |
  | `ReadyToInstall`, `NeedsUserAction`, `ABORTED` | è pronta la versione X; l'app si chiude qualche secondo | Aggiorna ora (`NOW`; intent di conferma lanciato una volta per richiesta) |
  | `Scheduled` | informativo: si installerà quando esci dall'app | — |
  | `BLOCKED` | Samsung: Impostazioni → Sicurezza e privacy → Blocco automatico → disattiva, riprova, poi riattivalo; altrove testo generico | Riprova |
  | `STORAGE` | spazio pieno, liberane e riprova | Riprova |
  | `NETWORK`, `TIMEOUT` | nessun banner; nella schermata «riproverà da solo» | — |
  | altri errori | «non devi fare nulla, avvisa %s (codice X)», `@string/update_contatto` = Mirko | — |
  | versione avviata > registrata | una volta: «PaintLapse è stata aggiornata alla versione X» | Ho capito |
- **`DebugUpdateActivity` rimossa** con la sua voce nel manifest staging: la schermata la sostituisce in ogni build.

## Passi (un commit ciascuno, ognuno compila)
1. WorkManager in catalogo e `build.gradle.kts`; FOREGROUND_SERVICE rimosso.
2. Motore: `InstallTiming` e fallback in `UpdateInstaller`; `Scheduled`, `ReadyToInstall`, `TIMEOUT`, `skipVersionCode`,
   `onOutcome`; test di policy aggiornati. Provare subito la differita sull'emulatore (vedi Rischi).
3. `UpdateRecord`, store, `UpdateRules.kt` + `UpdateRulesTest` (retry, busy, autoCheck, skip, chiave, «aggiornata»).
4. `UpdateCoordinator`, `UpdateWorker`, pianificazione in `PaintLapseApp`, avvio in `MainActivity`; log con trigger e tentativo.
5. UI: `UpdateMessages.kt` + `UpdateMessagesTest` (ogni errore/stato ha testo e azione, ramo Samsung), banner,
   `UpdateScreen`, menu, NavKey, stringhe; rimozione `DebugUpdateActivity`.
6. Script, verifica, README, concetti.

## File toccati
Catalogo, `app/build.gradle.kts`, manifest main e staging; `update/` (`UpdateState`, `UpdatePolicy`, `UpdateInstaller`,
`UpdateManager`, nuovi `UpdateRecord`, `UpdateRules`, `UpdateCoordinator`, `UpdateWorker`); `ui/update/` nuovi
(`UpdateMessages`, `UpdateBanner`, `UpdateScreen`, `UpdateViewModel`); `AppContainer`, `PaintLapseApp`, `MainActivity`,
`AppNavigation`, `PaintingListScreen`, `strings.xml`; test JVM; `scripts/`; `docs/concetti/`.

## Verifica (emulatore, staging; screenshot in `verifiche/05/`)
- `verifica.sh`, `verifica.sh assembleStaging assembleRelease`, `controlla-dex.sh`; `aapt2 dump permissions` senza
  FOREGROUND_SERVICE; il worker sopravvive a R8 (regole consumer di WorkManager).
- Avvio: build 1 via `installa.sh staging`, `pubblica-locale.sh 2`, riapertura → annotare se c'è `SecurityException`;
  banner «Aggiorna ora» → installata. `pubblica-locale.sh 3`, riapertura → `Scheduled`; HOME → 3 installata da sola;
  riapertura → «aggiornata alla versione 3» una sola volta.
- Worker: `worker-aggiornamento.sh stato` (vincolo UNMETERED); `pubblica-locale.sh 4`, app in background, `esegui` →
  4 installata. `rete.sh consumo` → `esegui` (senza `-f`) non parte; `rete.sh normale`.
- Retry: `pubblica-locale.sh stop`, `esegui -f` × 3 → tentativi 0,1,2, poi `success`, nessun banner.
- Errori, testo e screenshot ciascuno: permesso negato + «Apri impostazioni» + ritorno → nuovo controllo;
  `--sha-errato` (e il giro automatico seguente non riscarica); `--firma-diversa`; conferma annullata; banner chiuso
  assente dopo `riavvia-processo.sh` ma visibile in «Aggiornamenti». `BLOCKED`/`STORAGE`/Samsung: solo test JVM.
- Release: nessun job (`stato` vuoto), schermata «aggiornamenti non attivi». A fine lavoro: `pubblica-locale.sh stop`, `rete.sh normale`.

## Rischi
- Installazione differita con `USER_ACTION_NOT_REQUIRED` o senza installer of record diversa dalla doc: se
  inaffidabile, worker `NOW` e avvio `ReadyToInstall`; annotarlo nel README.
- Wifi spento sull'emulatore potrebbe non bastare per la rete a consumo: in subordine `cmd netpolicy set
  metered-network <ssid> true`, o verifica del vincolo solo con `dumpsys jobscheduler`.
- Nomi dei menu One UI in italiano non verificabili qui: in «Serve Mirko», da controllare sul Samsung.

## Concetti per il README
Nuovi: `workmanager` (periodico, vincoli, backoff, unique work; paragone: scheduler di Laravel + code),
`sharedpreferences`. Da estendere: `packageinstaller-e-autoaggiornamento` (vincoli, installer of record). Presenti:
`application-e-di-manuale`, `viewmodel-e-stateflow`, `coroutine-e-cancellazione`, `broadcastreceiver-e-pendingintent`,
`navigation3`, `strings-xml`, `composable-e-stato`.

## Strumenti proposti
- `scripts/worker-aggiornamento.sh stato|esegui [-f]`: job dell'app da `dumpsys jobscheduler` (vincoli soddisfatti
  sì/no), `cmd jobscheduler run [-f]`, righe `PaintLapseUpdate`.
- `scripts/rete.sh consumo|normale|stato` (solo emulatore): `svc wifi`, stato metered da `dumpsys connectivity`.
- `controlla-aggiornamento.sh` riscritto: app → ⋮ → Aggiornamenti → «Controlla ora», esito mostrato e log.
