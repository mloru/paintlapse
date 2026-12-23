# Unità 05 — revisione (Opus; area delicata)

**Esito: approvata con correzioni** (1 e 2 da sistemare prima del merge; il resto a scelta).

## Verifiche rieseguite (emulatore API 36, 2026-12-21)
- `verifica.sh`, `assembleStaging assembleRelease`, `controlla-dex.sh`: OK. Permessi della release: nessun
  `FOREGROUND_SERVICE`; `DebugWorkerReceiver` presente solo nello staging. Release installata: nessun job, nessun log.
- Build 1 installata con `adb install` (installer nullo, permesso non concesso) + manifest 2:
  - **avvio** → banner permesso → «Apri impostazioni» → attivato → ritorno: nuovo controllo, differita rifiutata
    (`SecurityException`) → banner «Aggiorna ora» → 2 installata **senza dialogo di conferma** → riaperta: «aggiornata alla versione…»;
  - **worker con app visibile** → differita rifiutata → `ReadyToInstall` (il banner chiuso resta chiuso); HOME: nulla;
  - **worker con app in background** → `NOW` → 2 installata senza conferma; il worker ucciso riparte nel processo nuovo
    (tentativo 1 → `UpToDate`); il job periodico sopravvive all'aggiornamento.
- Differita (app ora installer of record): manifest 3 → `Scheduled` → HOME → installata. Retry a server fermo: 0, 1, 2 → `SUCCESS`.
- Nessun percorso resta bloccato per l'adb install. I problemi sotto riguardano fallimenti **dopo** il primo aggiornamento.

## Problemi
1. **Importante (quasi bloccante)** — `update/UpdateManager.kt:133`, `update/UpdateRules.kt:36`. Un esito tardivo della
   differita (arriva quando `waiter` è vuoto) ha `versionCode = null`. Se è un fallimento non riprovabile (es. `BLOCKED` con
   Auto Blocker riattivato, `STORAGE`, `INCOMPATIBLE`), `skipVersion` restituisce `null`: alla prossima apertura l'avvio
   riscarica, riprogramma e il record diventa `SCHEDULED`, coprendo l'errore prima che lei lo legga. Ciclo silenzioso a ogni
   uscita dall'app: proprio ciò che CLAUDE.md (feature 0) vieta, e scenario realistico sul Samsung.
   Correzione: in `recordFor`, per `Failed`/`NeedsUserAction` senza versione usare `previous.versionCode` se
   `previous.outcome == SCHEDULED` (oppure salvare l'id della sessione con `Scheduled`); test in `UpdateRulesTest`.
2. **Importante** — `update/UpdateInstaller.kt:99`. `commitDeferred` intercetta solo `SecurityException`. Qualunque altra
   eccezione dell'API differita (non provata su One UI) finisce nel `catch (RuntimeException)` esterno → `INSTALL_FAILED`,
   non riprovabile. A quel punto `skipVersion` fa saltare quella versione anche al worker (che userebbe `NOW` e
   riuscirebbe), e il messaggio non ha pulsanti. Correzione: nella differita, ogni `RuntimeException` → abbandono +
   `NOT_ALLOWED` (con log), così si torna a «Aggiorna ora» e al worker. In più, valutare di non applicare `skipVersion` quando
   l'errore viene dal ramo differito.
3. **Minore** — `update/UpdateRules.kt:17` (`workerDecision`). Se il worker trova un giro in corso (stato transitorio)
   risponde `SUCCESS` e perde il turno del giorno. Visto al primo avvio dopo `adb install`: avvio e job periodico partono
   insieme. Meglio `RETRY` (resta nel limite dei 2 tentativi) oppure attendere il mutex.
4. **Minore** — `update/UpdateCoordinator.kt:86`. Il primo piano si valuta all'inizio del giro del worker, non al
   commit. Se lei apre l'app mentre il download è in corso, `NOW` chiude l'app sotto le sue mani. Basta passare a `commit`
   una funzione che decide il timing al momento del commit.
5. **Minore** — `src/staging/AndroidManifest.xml:6`. `DebugWorkerReceiver` è esportato senza permesso: qualunque app
   sul dispositivo di sviluppo può far partire un'installazione immediata. Aggiungere `android:permission="android.permission.DUMP"`
   (la shell di adb ce l'ha, come per il `DiagnosticsReceiver` di WorkManager).
6. **Da verificare sul Samsung** — `res/values/strings.xml:38,41`. (a) Con Auto Blocker attivo, l'interruttore
   «Consenti da questa origine» è bloccato: il testo del permesso, su Samsung, dovrebbe dire di disattivare prima Auto
   Blocker. (b) «A fine aggiornamento riattivalo»: se Auto Blocker blocca anche gli aggiornamenti successivi, ogni
   aggiornamento chiederà la stessa trafila e l'automatismo della feature 0 non funziona più. Serve una decisione di Mirko
   (lasciarlo spento?). Il percorso «Sicurezza e privacy → Blocco automatico» è scritto a memoria.
7. **Minore (documentazione)** — `README.md:10,29`. Va detto esplicitamente che sull'emulatore il primo aggiornamento
   dopo `adb install` **non** ha chiesto conferma, né con «Aggiorna ora» né dal worker. CLAUDE.md dice il contrario: è da
   provare sul Pixel e poi sull'A25. Il «criterio della feature 0 rispettato» vale per ora solo sull'emulatore.

## Punti controllati senza rilievi
Vincoli del worker (UNMETERED, batteria, spazio), `UPDATE` come policy, backoff, mai `failure()`, nessuna notifica;
contatore delle attività (rotazione: passa da 1 a 0 a 1 per un istante, trascurabile; multi-window: entrambe le app
risultano «started»; processo nuovo: 0); `commit()` e chiave del banner chiuso; release senza URL (nessuna rete, job
cancellato); testi italiani chiari; script (`solo_dispositivi_sviluppo` in `worker-aggiornamento.sh esegui` e
`controlla-aggiornamento.sh`, `rete.sh` solo sull'emulatore).

## Fuori dal diff
- `INTERNET` resta dichiarato anche nella release senza URL (dalla 04): innocuo, ma da ricordare per la consegna.

## Esito delle correzioni
1. **Corretto** — `recordFor`: `Failed`/`NeedsUserAction` senza versione ereditano quella della `SCHEDULED` precedente, quindi `skipVersion` salta la versione; test `esitoTardivoDiUnaDifferitaEreditaLaVersioneEVieneSaltato`.
2. **Corretto** — `commitDeferred` intercetta ogni `RuntimeException` (log con classe e messaggio) → abbandono + `NOT_ALLOWED` → «Aggiorna ora» e worker. `skipVersion` non serve più per quel ramo (nessun `Failed` non riprovabile ne esce).
3. **Corretto** — `workerDecision`: stato transitorio (`isBusy`) → `RETRY` entro `MAX_WORKER_RETRIES`; test `workerConGiroInCorsoRiprovaMaConLimite`.
4. **Corretto** — `checkAndInstall`/`commit` prendono `() -> InstallTiming`, valutato subito prima del commit (dopo download e copia); il worker legge `isAppInForeground()` lì. Riprovato sull'emulatore: avvio → «Aggiorna ora» → 2; worker con app in background → `timing=NOW` → 5.
5. **Corretto** — `DebugWorkerReceiver` con `android:permission="android.permission.DUMP"`; `worker-aggiornamento.sh esegui` funziona ancora dalla shell.
6. **Testo corretto, decisione a Mirko** — testo Auto Blocker neutro («disattiva temporaneamente Blocco automatico… poi torna qui e tocca Riprova»), aggiunto anche al testo del permesso; i nomi dei menu One UI restano da verificare sul Samsung. In BACKLOG "Serve Mirko": decisione su Auto Blocker.
7. **Corretto** — README: il primo aggiornamento dopo `adb install` sull'emulatore non chiede conferma; criterio della feature 0 provato solo lì, da provare su Pixel e A25.

## Verifica delle correzioni (Opus, 2026-12-21)
**Esito: OK, nessun difetto bloccante.** `scripts/verifica.sh` → `verifica OK: assembleDebug lint testDebugUnitTest`.
1. **OK** — `UpdateRules.kt:33,37,41`: l'esito tardivo eredita la versione della `SCHEDULED`; `skipVersion` la salta, quindi
   avvio e worker non riscaricano né riprogrammano: l'errore resta visibile. Salto solo per i trigger automatici: per
   `BLOCKED`/`STORAGE` il banner ha «Riprova» (`UpdateMessages.kt:52-56`) → `installNow` con `skipVersionCode = null`, e
   «Controlla ora» resta in «Aggiornamenti»; dopo che lei sistema permesso o Auto Blocker il pulsante funziona. `ABORTED`
   → «Aggiorna ora». Errori riprovabili (`TIMEOUT`) non saltati, ma al massimo un giro per avvio/worker. Esiti superati
   da una versione più nuova: `isStale` li scarta.
2. **OK** — `UpdateInstaller.kt:102`: ogni `RuntimeException` della differita → abbandono + `NOT_ALLOWED` → `ReadyToInstall`
   → «Aggiorna ora» (`NOW`) e worker (`READY_TO_INSTALL` non lo ferma; a app in background usa `NOW`).
3. **OK** — `UpdateRules.kt:18-21`: `isBusy` → `RETRY` solo con `runAttemptCount < MAX_WORKER_RETRIES`; test copre 0, 1, 2.
4. **OK** — `UpdateInstaller.kt:79`: `timing()` valutato dopo copia e `fsync`, subito prima del commit; `isAppInForeground`
   legge un `AtomicInteger` (sicuro dal thread IO).
5. **OK** — `src/staging/AndroidManifest.xml`: `android:permission="android.permission.DUMP"`.

Note non bloccanti (preesistenti, nessuna correzione richiesta ora):
- `UpdateManager.kt:98-101`: se l'esito della differita arrivasse tra `commitSessionAfterInstallConstraintsAreMet` e
  `finish(Scheduled)` (lei esce dall'app in quei millisecondi), `finish` sovrascriverebbe il fallimento con `SCHEDULED`:
  errore nascosto per 24 h, poi nuovo giro visibile. Nessun ciclo; finestra trascurabile.
- `NEEDS_USER_ACTION` tardivo (conferma chiesta dalla differita): dopo 24 h l'avvio riscarica e riprogramma, al massimo una
  volta al giorno e con il banner visibile a ogni giro. Da tenere d'occhio sul Pixel/A25 se la differita chiede conferma.
