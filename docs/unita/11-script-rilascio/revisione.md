# Unità 11 — revisione

**Esito: approvata con correzioni** (nessun bloccante; i punti 1–3 vanno sistemati prima del primo rilascio vero).

## Verifiche rieseguite dal revisore
- Rifiuti: URL vuoto (gradle.properties), `http://`, `HTTPS://`, branch `feature/…` senza `--consenti-branch`, versionCode 0.
- Run completo con `--url https://example.invalid/paintlapse/update.json`, versionCode 7, note con accenti (25 s, build in cache):
  manifest con i 5 campi del parser, `apkUrl` assoluto https nella cartella del manifest, sha256 = `sha256sum` dell'APK,
  `apksigner` → impronta `5a1e1279…620c` (= README 01), `aapt2` → 7 / `1.0-revprova`, archivio identico a `rilasci/7/`
  (cartella 700), tag annotato con versionCode nel messaggio, working tree pulita. APK 4,1 MB, `mapping.txt` 54 MB.
- `build.gradle.kts`: `assembleRelease` senza `-P` → 1 / `1.0`; `assembleDebug -PversionCode=9` → 1 (ignorato);
  `assembleStaging -PversionCode=4` → 4. Nessun effetto collaterale sulle build normali.
- `keystore.properties` non viene mai stampato; `/rilasci/` è in `.gitignore`. Tag, `rilasci/` e archivi di prova cancellati.

## Problemi
1. **Importante — versionCode controllato solo contro l'archivio locale** (`scripts/rilascia.sh:47-55`). Su una macchina
   nuova, o con l'archivio perso, `ULTIMO=0` e si può rifare il versionCode 1: il telefono ignora in silenzio ogni manifest
   ≤ alla versione installata, quindi niente più aggiornamenti finché qualcuno non se ne accorge. Correzione: prendere il
   massimo tra (a) archivio, (b) manifest pubblicato (`curl -fsSL "$URL"` → `versionCode`; 404 accettato solo se l'archivio
   è vuoto, errore di rete = rifiuto salvo un `--offline` esplicito), (c) tag locali (`git for-each-ref refs/tags/v*
   --format='%(contents)'`, il messaggio contiene già «versionCode N»). Rendere consigliato, non «opzionale», il push del tag.
2. **Importante — l'URL del manifest non è vincolato tra un rilascio e l'altro** (`rilascia.sh:21,35-44`). L'URL è dentro
   l'APK di lei ed è definitivo, ma: `--url` è accettato anche su master/develop senza flag di prova e non lascia traccia in git;
   se `updateManifestUrl` cambia (refuso corretto, repository rinominato) lo script non se ne accorge e Mirko pubblicherebbe
   all'URL nuovo, che il telefono non legge mai. Correzione: salvare l'URL in `rilasci/<N>/url.txt` (e nell'archivio e nel
   messaggio del tag); rifiutare se diverso da quello dell'ultimo rilascio archiviato; `--url` ammesso solo con
   `--consenti-branch` (o uguale a gradle.properties).
3. **Importante — istruzioni del giorno della prima installazione incomplete** (`docs/unita/11-script-rilascio/README.md:44-53`,
   `docs/BACKLOG.md:41`). Per chi non conosce Android mancano: attivare Opzioni sviluppatore e Debug USB sul Samsung
   (7 tocchi su «Numero build») e autorizzare il PC nel popup; `adb devices` deve mostrare **un solo** dispositivo (Pixel
   scollegato, emulatore spento, oppure `adb -s <seriale>`); la regola del telefono di lei: **solo l'APK di `rilasci/<N>/`,
   mai Run/Debug da Android Studio** (installerebbe la debug con un'altra firma: `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, e AS
   propone di disinstallare = dati persi); se `adb install` dà quell'errore, fermarsi e **mai** `adb uninstall`; dopo
   l'installazione aprire l'app una volta e cosa aspettarsi al primo aggiornamento (permesso «Installa app sconosciute» /
   conferma, unità 04-05); dove si trova Auto Blocker (nome del menu da verificare, vedi «Serve Mirko»); spegnere il Debug
   USB a fine installazione. Nella voce di BACKLOG aggiungere almeno la regola «solo release, mai Android Studio, mai uninstall».
4. **Minore — versionCode senza limite superiore** (`rilascia.sh:31`). `99999999999` supera i controlli, fa girare
   `verifica.sh` e fallisce solo dopo in Gradle (`toInt()`). Android accetta al massimo 2100000000: controllarlo subito.
5. **Minore — verifica dopo la pubblicazione debole** (`rilascia.sh:139`). `curl -fsSI` dice solo che l'URL risponde.
   Stampare anche `curl -fsSL <URL> | diff - rilasci/<N>/manifest.json` e `curl -fsSL <apkUrl> | sha256sum` (o uno script
   `controlla-pubblicazione.sh <N>`): un APK pubblicato sbagliato verrebbe scartato dal telefono a ogni controllo.
6. **Minore — permessi e percorso dell'archivio** (`rilascia.sh:46,111-113`). La cartella base è creata con l'umask (775 qui):
   `mkdir -m 700` anche per lei. Un `PAINTLAPSE_ARCHIVIO` relativo viene risolto dopo `cd "$ROOT"` e finisce dentro il
   repository: pretendere un percorso assoluto.
7. **Minore — stato** (`docs/BACKLOG.md`): la nota «11 (fatto)» in «Note per le unità» precede la revisione; la riga usa
   `in corso (revisione)` mentre la legenda prevede `in revisione`.
8. **Minore — «il telefono lo prende da solo»** (`README.md:53`): vero solo con Auto Blocker disattivato e permesso concesso;
   rimandare alla decisione aperta in «Serve Mirko».

## Fuori dal diff
- `app/build.gradle.kts:49-51`: una release fatta a mano (`assembleRelease`, `installa.sh release`, «Generate Signed APK»)
  con URL vuoto produce solo un avviso: APK con la firma giusta, versionCode 1, che non si aggiornerà mai. Se finisse sul
  telefono di lei sarebbe un vicolo cieco. Valutare un `versionName` riconoscibile (es. `1.0-locale`) quando mancano `-P`, così
  l'app lo mostra e l'errore si vede.

## Esito delle correzioni
1. **Corretto.** `rilascia.sh` richiede versionCode > massimo tra archivio, tag `v*` (versionCode nel messaggio) e manifest pubblicato (`curl` da URL); manifest non leggibile = errore, salvo `--primo-rilascio` (solo senza tag né archivio, e se online non esiste già). Provato con `curl` finto: 404, rete assente, versionCode 5 online, archivio e tag persi.
2. **Corretto.** URL registrato in `url.txt` (rilasci/, archivio) e nel messaggio del tag; dal secondo rilascio un URL diverso è rifiutato, `--cambia-url` lo ammette con avviso; `--url` diverso da gradle.properties solo con `--consenti-branch`.
3. **Corretto.** README 11 («Il giorno della prima installazione», 14 passi) e voce BACKLOG riscritti: Opzioni sviluppatore/Debug USB, Auto Blocker, un solo dispositivo, solo APK di `rilasci/<N>/`, `INSTALL_FAILED_UPDATE_INCOMPATIBLE` = fermarsi, primo aggiornamento, rimando alla decisione su Auto Blocker, Debug USB spento a fine.
4. **Corretto.** versionCode ≤ 2100000000, controllato prima di qualsiasi build.
5. **Corretto.** Nuovo `scripts/controlla-pubblicazione.sh <N>` (manifest identico + sha256 dell'APK online), citato nel riepilogo dello script.
6. **Corretto.** Cartella base dell'archivio creata con `mkdir -m 700`; `PAINTLAPSE_ARCHIVIO` relativo rifiutato.
7. **Corretto.** Stato `in revisione` e nota 11 in BACKLOG aggiornate.
8. **Corretto.** README: «da solo» solo con Auto Blocker disattivato e permesso concesso; rimando a «Serve Mirko».
- **Fuori dal diff — corretto.** `assembleRelease` con `updateManifestUrl` vuoto ora è un errore Gradle; `-PconsentiUrlVuoto` per i controlli di sviluppo (aggiornati `controlla-dex.sh` e la documentazione; `rilascia.sh` passa sempre l'URL). Verificato: senza flag fallisce, con flag compila. Non fatto: `versionName` riconoscibile per release locali (l'errore rende il caso impossibile senza flag).
