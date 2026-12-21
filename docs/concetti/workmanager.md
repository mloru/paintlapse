# WorkManager (lavori in background)

`WorkManager` esegue lavori che devono **partire anche se l'app è chiusa** e sopravvivere al riavvio del telefono,
quando il sistema lo ritiene opportuno. Paragone PHP: lo scheduler di Laravel (`schedule->daily()`) più le code
(`dispatch`) con i *middleware* dei vincoli (rete, batteria) e i *retry* con backoff, ma dentro il telefono.

## I pezzi (`update/UpdateWorker.kt`, `UpdateCoordinator.schedule()`)
- **Worker**: la classe che fa il lavoro. `CoroutineWorker.doWork()` è una funzione `suspend` e restituisce
  `Result.success()`, `Result.retry()` o `Result.failure()`. Qui: `UpdateWorker`.
- **WorkRequest**: la richiesta. `PeriodicWorkRequestBuilder<UpdateWorker>(24, HOURS)` = job periodico (minimo 15 min).
- **Constraints**: condizioni per partire. Noi: `NetworkType.UNMETERED` (wifi, non a consumo), batteria e spazio non bassi.
- **Backoff**: dopo `retry()` il lavoro riparte dopo un'attesa crescente (`EXPONENTIAL`, 30 min). `runAttemptCount`
  dice a che tentativo siamo (0, 1, 2…): lo usiamo per fermarci a 3, mai retry infinito.
- **Unique work**: `enqueueUniquePeriodicWork("aggiornamento", policy, request)`: un solo job con quel nome.
  `KEEP` ignora le richieste successive, `UPDATE` aggiorna le specifiche senza azzerare il periodo (scelto),
  `CANCEL_AND_REENQUEUE` azzererebbe il periodo a ogni avvio dell'app.

## Cose da sapere
- Il worker gira nel **processo dell'app** (se non c'è, lo crea: `Application.onCreate` viene eseguita).
- Non si può anticipare un job periodico (né uno in backoff), nemmeno con `cmd jobscheduler run`: WorkManager risponde
  «executed before schedule». Per provarlo c'è, solo in staging, `DebugWorkerReceiver` (un job una tantum con gli stessi vincoli).
- Dietro le quinte usa `JobScheduler`: `scripts/worker-aggiornamento.sh stato` legge `dumpsys jobscheduler`.
- Il primo giro di un job periodico parte subito (appena i vincoli sono soddisfatti), poi ogni 24 h circa.
- Niente notifiche: il worker non è un servizio in primo piano (per questo `FOREGROUND_SERVICE` è tolto dal manifest).
