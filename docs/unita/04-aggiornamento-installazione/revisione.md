# Unità 04 — revisione (Opus, effort high)

**Esito: approvata con correzioni** (nessun bloccante; 1–3 da correggere prima della 05/del rilascio).

## Verifiche rieseguite (emulatore API 36, 2026-12-21)
- `verifica.sh` (lint + test JVM), `assembleStaging assembleRelease`, `controlla-dex.sh` staging: OK. Mapping R8 presente
  per release e staging; nessuno dei due debuggable; release senza `networkSecurityConfig` né `DebugUpdateActivity`;
  `UPDATE_MANIFEST_URL` vuoto in debug/release, `http://127.0.0.1:8000/update.json` in staging.
- Criterio: `installa.sh staging` (build 1, installer null) → `pubblica-locale.sh 2` → build 2 installata **senza
  conferma** (installer = l'app); poi 3 sopra 2 senza conferma. Errori: `--sha-errato` → `HASH_MISMATCH`,
  `--firma-diversa` → `APK_INVALID` (firma), server spento → `NETWORK`. Release reinstallata: nessuna riga
  `PaintLapseUpdate`. Server e `adb reverse` chiusi; emulatore lasciato con la release (versionCode 1).
- Catena di sicurezza: niente path traversal (nomi in cache da `versionCode` Long), cache svuotata a ogni giro, `.part`
  cancellato su errore/cancellazione, SHA-256 sullo stream, redirect https→http non seguiti da `HttpURLConnection`,
  cleartext solo in staging, receiver non esportato con PendingIntent esplicito, firma confrontata prima del commit.
  TOCTOU tra verifica e sessione: file in storage privato, rischio trascurabile.
- `UPDATE_PACKAGES_WITHOUT_USER_ACTION`: necessario (senza, `USER_ACTION_NOT_REQUIRED` è ignorato), permesso `normal`,
  coerente con "niente permessi che non servono". Spiega anche perché la prima conferma dopo `adb install` non compare:
  la regola di sistema accetta "installer di record **oppure** l'installer aggiorna sé stesso".

## Problemi
1. **Importante** — `UpdateManager.kt:77-80,105-115`, `UpdateInstaller.kt:24`. L'esito non è legato alla sessione.
   `pendingResult` è impostato *prima* di `installer.commit()`, che abbandona le sessioni vecchie: se una sessione
   precedente era già committed (es. `NeedsUserAction` mai confermata, o giro andato in timeout), l'abbandono le fa
   recapitare `STATUS_FAILURE_ABORTED` e questo completa il deferred del giro **nuovo** → `Failed(ABORTED)` mentre
   l'installazione vera prosegue. Stesso effetto con un esito tardivo di un giro scaduto. Inoltre `pendingResult` e
   `pendingVersionCode` sono letti dal main thread (receiver) e scritti dal thread della coroutine (nella 05 un worker
   su `Dispatchers.Default`) senza `@Volatile`. Correzione: `commit()` restituisce l'id di sessione; abbandonare le vecchie
   sessioni prima di creare il deferred; il receiver passa `PackageInstaller.EXTRA_SESSION_ID` e `onInstallResult`
   completa il deferred solo se l'id coincide (lo stato può aggiornarsi comunque); campi `@Volatile` o un unico
   `AtomicReference<Pending(sessionId, versionCode, deferred)>`. Test JVM sulla logica di corrispondenza, se estratta.
2. **Importante** — `scripts/installa.sh:112`. `installa.sh staging` (e `debug`) installa su qualunque dispositivo
   collegato da solo, anche il Samsung di lei. Uno staging lì ha il manifest su `127.0.0.1`: non si aggiornerebbe mai
   più e servirebbe un `adb install -r` a mano (dati salvi, ma nessun rimedio remoto). Correzione: per `staging`/`debug`
   su un non-emulatore, consentire solo i seriali in una lista di dispositivi di sviluppo (es. `scripts/.dispositivi-sviluppo`,
   fuori da git, con il seriale del Pixel) oppure rifiutare se `ro.product.model` è `SM-A25*`; messaggio chiaro.
3. **Importante** — `app/build.gradle.kts:37`, `gradle.properties:25`. Una release con `updateManifestUrl` vuoto (o in
   http, bloccato dal network config) installata sul telefono di lei non potrà mai aggiornarsi da sola. Ora nulla lo
   impedisce. Correzione: in Gradle errore se l'URL di release non è vuoto e non inizia con `https://`; avviso visibile se
   vuoto; il futuro `rilascia.sh` deve rifiutare l'URL vuoto (annotarlo in BACKLOG accanto alla nota 04/05).
4. **Minore** — `UpdateManager.kt:44`. Con un giro già in corso `checkAndInstall()` restituisce lo stato transitorio
   (`Checking`, `Downloading`…), contro il KDoc ("stato finale di questo giro"). Il worker della 05 lo scambierebbe per un
   esito. Correzione: aggiornare il KDoc e farlo gestire nella 05 (es. `Busy`), oppure attendere la fine del giro.
5. **Minore** — `UpdateManager.kt:86-88`. Cancellazione durante `Installing`: lo stato resta `Installing` finché arriva
   l'esito (che può arrivare in un altro processo o mai, se la sessione viene abbandonata dal giro successivo). Annotare
   per la 05, o riportare a `Idle` dopo il timeout.
6. **Minore** — `UpdateInstaller.kt:30-32`. `createSession`/`openSession` sono fuori dal `try`: un `IOException` diventa
   `INSTALL_FAILED` generico (non `STORAGE`) e la sessione creata resta fino al giro dopo. Spostarli nel `try` con
   `abandonSession(id)`.
7. **Minore** — `DebugUpdateActivity.kt:40-42` (solo staging). `LaunchedEffect(s)` rilancia la conferma a ogni
   ricreazione dell'attività (rotazione), perché lo stato `NeedsUserAction` resta nel manager.
8. **Minore (doc)** — `docs/concetti/packageinstaller-e-autoaggiornamento.md`, "Perché a volte chiede conferma": dire
   che la condizione è "installer di record *oppure* l'app aggiorna sé stessa"; da qui l'assenza della conferma anche
   dopo `adb install` (atteso uguale su Pixel e Samsung, da confermare).

## Fuori dal diff
- `CLAUDE.md`, feature 0: "Il primo aggiornamento dopo l'installazione via ADB richiede una conferma" non corrisponde a
  quanto osservato (vedi punto 8). Decide Mirko se aggiornarlo dopo la prova sul Pixel.
- Script del merge `chore/strumenti-aggiornamento`: le sole operazioni distruttive (`adb uninstall` in `installa.sh`)
  sono protette da `solo_emulatore`; `pubblica-locale.sh`, `controlla-aggiornamento.sh`, `versione-app.sh`,
  `manifest-aggiornamento.sh` non cancellano dati. Le correzioni fatte nella feature (pid, SIGPIPE) sono giuste.

## Esito delle correzioni
1. Corretto: `InstallWaiter` (nuovo, test JVM `InstallWaiterTest`) lega l'attesa a `EXTRA_SESSION_ID` (`AtomicReference`); `commit()` abbandona le sessioni vecchie e poi chiama `onSessionCreated(id)` prima del commit; gli esiti di altre sessioni si ignorano (anche per lo stato). Riprovato: build 2 sopra 1 senza conferma, `HASH_MISMATCH`, `NETWORK`.
2. Risolto dal branch `fix/strumenti-dispositivi` (lista `scripts/dispositivi-sviluppo.txt`); la guardia è stata estesa anche a `controlla-aggiornamento.sh`.
3. Corretto: Gradle dà errore se `updateManifestUrl` non è vuoto e non è https, avvisa se è vuoto con un task `release`; piano/README/BACKLOG dicono che `rilascia.sh` deve rifiutare l'URL vuoto.
4. Corretto: KDoc di `checkAndInstall()` (stato transitorio = «occupato»); nota per la 05 in BACKLOG.
5. Annotato per la 05 in BACKLOG (stato `Installing` dopo cancellazione: l'esito tardivo ora si applica correttamente).
6. Corretto: `createSession`/`openSession` dentro il `try`, con `abandonSession(id)` su errore (`IOException` → `STORAGE`).
7. Corretto: la conferma si rilancia una sola volta per richiesta (`rememberSaveable` sull'identità dell'intent).
8. Corretto: documento sui concetti aggiornato («installer di record oppure l'app aggiorna sé stessa»).

## Verifica delle correzioni
Correzioni verificate: OK (problemi 1, 4, 5, 6; `verifica.sh` OK). Controllati: correlazione per `EXTRA_SESSION_ID`;
ordine abbandono → `createSession` → `register` → commit (nessun esito può precedere la registrazione); esito tardivo
dopo il timeout e in un processo nuovo applicato (nessuna attesa, nessun giro); esiti di sessioni vecchie ignorati sia
prima sia dopo la registrazione; `AtomicReference` + `Mutex.isLocked` senza stati a metà rilevanti; sessione creata
abbandonata su `IOException`/`RuntimeException`, l'abbandono delle vecchie fuori dal `try` non crea sessioni.
Nota non bloccante: in `onInstallResult` `versionCode` è letto da `current()` separatamente da `deliver()`; un esito
tardivo senza giro porta `versionCode = null` (solo informativo).
