# BroadcastReceiver e PendingIntent

- **`Intent`**: messaggio con un'azione e dei dati ("fai questo"). Può avviare un'attività, un servizio o essere
  trasmesso a tutti i ricevitori interessati (**broadcast**).
- **`BroadcastReceiver`**: classe con `onReceive(context, intent)` dichiarata nel manifest (`<receiver>`).
  Il sistema la istanzia al bisogno, anche se il processo era morto (l'`Application` viene ricreata prima).
  Paragone PHP: un webhook o un listener di eventi; `onReceive` deve finire in pochi secondi, niente lavoro lungo.
- **`PendingIntent`**: un Intent "in busta" che consegni al sistema perché lo spedisca **a nome tuo**, più tardi.
  `PackageInstaller.commit` lo usa per dirci l'esito. Paragone: l'URL di callback che dai a un provider di pagamenti.

## Scelte in `UpdateInstaller` / `InstallResultReceiver`
- Intent **esplicito** (`setClass(context, InstallResultReceiver::class.java)`): nessun'altra app può intercettarlo.
- `android:exported="false"` sul receiver: lo raggiunge solo il sistema tramite il PendingIntent.
- `FLAG_MUTABLE`: il sistema deve poter **aggiungere** gli extra (status, intent di conferma) al nostro Intent;
  con `FLAG_IMMUTABLE` arriverebbero vuoti. Da Android 14 un PendingIntent mutabile deve essere esplicito.
- `requestCode` = id della sessione: PendingIntent diversi per sessioni diverse.
- Il receiver non fa logica: inoltra a `UpdateManager.onInstallResult` (raggiunto da `AppContainer`).
