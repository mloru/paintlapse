# PackageInstaller e auto-aggiornamento

Un'app può installare APK solo passando dal sistema: `PackageInstaller` è l'API per farlo. Paragone PHP: non è
`copy()` di un file, è come dare un pacchetto a `apt`/`composer` e aspettare l'esito del gestore.

## Il flusso (`update/UpdateInstaller.kt`)
1. `createSession(SessionParams)` → un id di sessione. `MODE_FULL_INSTALL` = APK completo (non split).
2. `openWrite` + copia dei byte + `fsync`: il file entra nella sessione.
3. `commit(intentSender)`: il sistema verifica firma, versione e permessi e installa. **L'esito non è il valore di
   ritorno**: arriva più tardi, come broadcast al `PendingIntent` ([broadcastreceiver-e-pendingintent.md](broadcastreceiver-e-pendingintent.md)).
4. Esiti (`EXTRA_STATUS`): `STATUS_SUCCESS` (0), `STATUS_PENDING_USER_ACTION` (-1, serve conferma: l'intent è in
   `EXTRA_INTENT`), poi i `STATUS_FAILURE_*` (ABORTED, BLOCKED, CONFLICT, INCOMPATIBLE, INVALID, STORAGE).

## Perché a volte chiede conferma e a volte no
`setRequireUserAction(USER_ACTION_NOT_REQUIRED)` è solo una **richiesta**. L'installazione è silenziosa solo se il
sistema è d'accordo: l'app deve avere il permesso `UPDATE_PACKAGES_WITHOUT_USER_ACTION` (normale, nel manifest),
deve essere l'installatore di record **oppure** l'app che aggiorna sé stessa (per questo, sull'emulatore, la conferma non è comparsa nemmeno dopo `adb install`, senza installatore; atteso uguale su Pixel e Samsung, da confermare) e deve
puntare a un targetSdk recente. Senza il permesso ogni aggiornamento chiedeva conferma, anche dopo il primo.

## Permesso «installa app sconosciute»
`REQUEST_INSTALL_PACKAGES` si dichiara nel manifest, ma l'utente lo concede nelle impostazioni
(`ACTION_MANAGE_UNKNOWN_APP_SOURCES`). Si legge con `packageManager.canRequestPackageInstalls()`. Sull'emulatore:
`adb shell appops set <pkg> REQUEST_INSTALL_PACKAGES allow`.

## Cosa si controlla prima di installare
SHA-256 del file (contro il manifest), poi `getPackageArchiveInfo(..., GET_SIGNING_CERTIFICATES)`: stesso pacchetto,
`versionCode` uguale al manifest e maggiore dell'installato, **stessi certificati di firma**. Il sistema rifiuterebbe
comunque una firma diversa, ma così l'errore è nostro e preciso (`APK_INVALID`). Vedi [firma-apk.md](firma-apk.md).

## L'app aggiornata uccide sé stessa
Durante l'installazione il processo vecchio viene terminato: l'esito `SUCCESS` arriva a un **processo nuovo**
(nei log, un pid diverso). La prova che è andata bene è il `versionCode` installato, non lo stato in memoria.

## Installare quando l'app non è in uso (unità 05)
Installare **sostituisce l'app e ne chiude il processo**: farlo mentre lei la usa sarebbe fastidioso. L'API
`commitSessionAfterInstallConstraintsAreMet(id, sender, InstallConstraints, timeout)` (API 34) attende che i vincoli
siano soddisfatti (`setAppNotForegroundRequired()` = l'app non è in primo piano) e poi fa il commit. Provato sull'emulatore:
- **Installer of record.** Il sistema la accetta solo se l'app è l'installatore del proprio pacchetto. Dopo un
  `adb install` (installatore nullo) lancia `SecurityException: Caller has no access to package…`; dopo il primo
  aggiornamento fatto dall'app va. Noi: differita rifiutata → `ReadyToInstall`, e il worker installa subito.
- **Si rivaluta solo al passaggio primo piano → sfondo.** Una sessione differita creata con l'app già in background
  resta in attesa finché lei non riapre l'app e ne esce (nel frattempo il worker, che gira a app chiusa, installa subito).
- L'esito arriva comunque al receiver, spesso **in un processo nuovo**; per questo l'esito si salva su disco
  ([sharedpreferences.md](sharedpreferences.md)) e si applica anche se nessun giro è in corso.
- `timeout` (24 h) scaduto → `STATUS_FAILURE_TIMEOUT`, per noi `UpdateError.TIMEOUT` (riprovabile).
