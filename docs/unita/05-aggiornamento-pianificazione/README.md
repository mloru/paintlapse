# Unità 05 — aggiornamento: controllo all'avvio e giornaliero, errori in italiano

## Cosa e perché
L'app ora si aggiorna da sola. A ogni apertura controlla il manifest (`UpdateCoordinator.checkOnStart`); una volta ogni
24 h lo fa anche un worker WorkManager, solo su rete non a consumo. Se trova una versione nuova la scarica e la installa:
dall'app aperta **quando lei ne esce** (installazione differita), dal worker **subito** (l'app è in background). Ogni esito
si salva in `SharedPreferences` e si vede in italiano: un banner in fondo alla lista dei quadri (chiudibile) e la schermata
⋮ → «Aggiornamenti» (versione, ultimo controllo, esito, «Controlla ora»). Niente notifiche, niente retry infinito: il worker
riprova al massimo 2 volte e solo per rete/timeout; un errore non riprovabile non viene più riscaricato dai trigger
automatici (i pulsanti manuali sì). Criterio della feature 0 rispettato **solo sull'emulatore**: build 2 installata sopra la 1 senza intervento.
**Attenzione:** CLAUDE.md prevede che il primo aggiornamento dopo `adb install` chieda una conferma; sull'emulatore **non** l'ha chiesta (né con «Aggiorna ora» né dal worker). Va provato sul Pixel e poi sull'A25.

## Come rivederla
`git log --oneline develop..HEAD`, poi in quest'ordine:
1. `update/UpdateInstaller.kt` e `UpdateManager.kt`: `InstallTiming` (NOW | WHEN_APP_CLOSED), `CommitResult`, `Scheduled`,
   `ReadyToInstall`, `skipVersionCode`, `onOutcome` (unico punto che registra gli esiti).
2. `update/UpdateRecord.kt` (record + `UpdateStore`) e `UpdateRules.kt` (regole pure) con `UpdateRulesTest`.
3. `update/UpdateCoordinator.kt` (chi innesca cosa), `UpdateWorker.kt`, `AppContainer.kt`, `PaintLapseApp.kt`, `MainActivity.kt`.
4. `ui/update/UpdateMessages.kt` (tabella esito → testo/azione) con `UpdateMessagesTest`; poi `UpdateViewModel`, `UpdateBanner`,
   `UpdateScreen`; `PaintingListScreen` (menu ⋮, slot del banner), `AppNavigation` (chiave `Updates`), `strings.xml`.
5. `src/staging/…/DebugWorkerReceiver.kt` (solo prove), manifest, `libs.versions.toml`, `scripts/`.

## Verifiche (emulatore API 36, staging minificato con R8; screenshot in `verifiche/05/`, fuori da git)
- `verifica.sh` (lint + 36 test JVM), `assembleStaging`, `assembleRelease`, `controlla-dex.sh` OK; `aapt2 dump permissions`
  della release: nessun `FOREGROUND_SERVICE` (restano WAKE_LOCK, ACCESS_NETWORK_STATE, RECEIVE_BOOT_COMPLETED di WorkManager).
- **Differita**, provata per prima: dopo `adb install` (installer nullo) → `SecurityException: Caller has no access to package`;
  dopo il primo aggiornamento fatto dall'app → accettata, `Scheduled` con l'app aperta, installata ~8 s dopo HOME, esito in un
  processo nuovo (3 volte su 3). **Ma** una differita creata con l'app già in background non scatta finché non si riapre e si esce
  dall'app (aspettato 2 min): da qui la scelta in "Decisioni".
- **Avvio:** build 1 (adb) + manifest 2 → banner «È pronto un aggiornamento» → «Aggiorna ora» → 2 installata. Poi manifest 3 →
  `Scheduled` → HOME → 3 installata da sola → riaperta: «PaintLapse è stata aggiornata alla versione …», una volta; con «Ho capito» sparisce.
- **Worker** (`worker-aggiornamento.sh`): job periodico 24 h con rete NOT_METERED, batteria e spazio non bassi (`stato`). Build 1 (adb)
  + manifest 5, app in background, `esegui` → 5 installata senza intervento. `rete.sh consumo` + `esegui`: il job non parte (CONNECTIVITY
  non soddisfatto); `rete.sh normale` → parte e installa. Server fermo: tentativi 0, 1, 2 (`RETRY`, `RETRY`, `SUCCESS`), nessun banner.
- **Errori** (testo + log): permesso tolto → banner «Apri impostazioni» → attivato dal sistema, ritorno nell'app → nuovo controllo da solo;
  `--sha-errato` → `HASH_MISMATCH` col codice; riaperta l'app, «versione 8 già fallita: salto il download» e banner chiuso assente, ma
  l'esito è leggibile in «Aggiornamenti»; «Controlla ora» invece riscarica; `--firma-diversa` → `APK_INVALID`; rete assente → testo
  «riproverò da solo» nella schermata, senza banner. Rotazione: nessun nuovo controllo. Release: nessun job, nessun log, schermata «non attivi».
- **Non provato sull'emulatore** (coperto solo da test JVM): conferma annullata (`ABORTED`), `BLOCKED` con testo Samsung, `STORAGE`. I nomi dei menu One UI nei testi («Sicurezza e privacy → Blocco automatico», «Consenti da questa origine») sono scritti a memoria: da verificare sul Samsung.
- **Dopo la revisione:** esito tardivo della differita senza versione (eredita quella della «programmata»), differita con qualunque eccezione → «Aggiorna ora», worker con giro in corso → `RETRY`, timing deciso al commit (non all'inizio del giro), `DebugWorkerReceiver` protetto da `DUMP`. Vedi `revisione.md`.
- Server, `adb reverse` e rete ripristinati; emulatore acceso con la **release** installata.

## Dopo le prove sul Pixel (23/12/2026)
- `UpdateBanner` applica `WindowInsets.navigationBars`: `Scaffold` non lo fa per una `bottomBar` scritta a mano, e con i tre tasti i
  pulsanti non si potevano toccare. Verificato con i tre tasti a densità 420.
- Play Protect può chiedere un controllo dell'app durante l'installazione: vedi `docs/diario.md`, «Prova dell'aggiornamento sul Pixel».

## Aggiunte del 26/12/2026
- **Niente download doppi:** se l'APK della versione del manifest è già in cache con lo SHA-256 giusto si usa quello (`UpdateManager.isDownloaded`).
- **«Installa ora» al posto di «Controlla ora»** quando c'è un aggiornamento pronto (`UpdateMessage.offersCheck`): rilegge comunque il manifest, quindi una versione
  ancora più nuova non si perde.
- **Errore `UNAVAILABLE`:** il server risponde ma manca il file (HTTP non 2xx). Prima diceva «rete assente».
- **Un controllo a vuoto non cancella l'aggiornamento pronto** (`recordFor`): era un bug, visto rosso nei test. Resta l'esito «pronto» e l'errore si annota
  accanto, così «Installa ora» senza rete dice perché non succede niente. Dopo un `TIMEOUT` la programmata diventa «da installare»: la sessione non c'è più.
- **Nome e novità prima di installare:** campo facoltativo `changelog` nel manifest (`scripts/manifest-aggiornamento.sh`: ultime 10 versioni, sotto i 48 KB), salvato in
  `UpdateRecord.offered`. Un testo strano o illeggibile fa sparire solo il pulsante, mai l'aggiornamento. **Si vede dall'aggiornamento successivo**
  a quello che contiene questa funzione. Se salta più di 10 versioni, il pulsante mostra solo le ultime.
- Provato sull'emulatore con le build 3 e 4: server spento, file tolto, installazione. Non provato sul Pixel.

## Decisioni prese in autonomia
- **Installazione differita solo con l'app aperta; il worker installa subito.** Il piano proponeva differita + ripiego (`ELSE_NOW`).
  Provando, la differita scatta solo al passaggio primo piano → sfondo: creata dal worker (app già in background) sarebbe rimasta
  appesa finché lei non usa l'app, tradendo il criterio della feature 0. Il worker quindi usa `NOW` se nessuna attività è visibile
  (contatore in `PaintLapseApp`), altrimenti la differita. `WHEN_APP_CLOSED_ELSE_NOW` è stato tolto. Alternativa scartata: differita ovunque.
- **`ReadyToInstall` non blocca il worker**, solo l'avvio: dopo `adb install` la differita è rifiutata, l'avvio mostra «Aggiorna ora» e
  il worker, a app chiusa, installa da solo.
- **Avvio:** il controllo parte anche quando l'attività è ripristinata dopo che il sistema ha ucciso il processo (non alla rotazione).
- **Prove del worker:** WorkManager non lascia anticipare il job periodico né un job in backoff (`cmd jobscheduler run` non basta). In
  staging c'è `DebugWorkerReceiver` (job una tantum, stessi vincoli, backoff 10 s): è quello che lancia `worker-aggiornamento.sh esegui`.
  `DebugUpdateActivity` è rimossa. Scartato: salire il periodo a 15 min.
- (Superata il 26/12/2026) **Messaggio senza numero di versione** nel banner «pronto» (il record non conosce il `versionName` del manifest); «aggiornata alla versione X» usa il nome installato.
- **Icone:** ⋮ e ← sono caratteri di testo con `contentDescription`, per non aggiungere `material-icons`.
- Il timeout di 120 s senza esito dal sistema ora dà `TIMEOUT` (riprovabile), non `INSTALL_FAILED`.
- WorkManager 2.12.0 porta `room-runtime` 2.7.0: l'unità 06 dovrà alzarla.

## Concetti
Nuovi: [workmanager](../../concetti/workmanager.md), [sharedpreferences](../../concetti/sharedpreferences.md). Estesi:
[packageinstaller-e-autoaggiornamento](../../concetti/packageinstaller-e-autoaggiornamento.md). Usati:
[application-e-di-manuale](../../concetti/application-e-di-manuale.md), [viewmodel-e-stateflow](../../concetti/viewmodel-e-stateflow.md),
[coroutine-e-cancellazione](../../concetti/coroutine-e-cancellazione.md), [broadcastreceiver-e-pendingintent](../../concetti/broadcastreceiver-e-pendingintent.md),
[navigation3](../../concetti/navigation3.md), [strings-xml](../../concetti/strings-xml.md), [composable-e-stato](../../concetti/composable-e-stato.md).

## Strumenti (scripts/README.md)
Nuovi: `rete.sh consumo|normale|stato`, `worker-aggiornamento.sh stato|esegui`; riscritto `controlla-aggiornamento.sh` (⋮ → Aggiornamenti → Controlla ora).
Aggiunti dopo (branch `chore/strumenti-staging`): `reinstalla-staging.sh [N]` e `prova-aggiornamento.sh N`.
Ciclo tipico: `reinstalla-staging.sh 1` → `prova-aggiornamento.sh 2` → `pubblica-locale.sh stop`.
