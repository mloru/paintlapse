# Unità 11 — script di rilascio

## Cosa e perché
`scripts/rilascia.sh <versionCode> <versionName> "<note>"` prepara in locale una versione da pubblicare: APK di release
firmato con la chiave definitiva, `manifest.json` per l'aggiornamento automatico, `mapping.txt` e una copia privata in
`~/paintlapse-rilasci/<versionCode>/`, più un tag git annotato `v<versionName>`. **Non fa push e non pubblica nulla**:
alla fine stampa i comandi che esegui tu (repository dei rilasci, `adb install -r`). Perché: pubblicare è un'azione verso
l'esterno, e un rilascio sbagliato (chiave diversa, URL vuoto, versione che non cresce, APK non firmato) rompe gli
aggiornamenti sul telefono di lei senza rimedio. Lo script controlla tutto prima di produrre qualcosa.
Cambio all'app: `-PversionCode`/`-PversionName` ora valgono anche per la release (prima solo staging); senza `-P` nulla cambia.

## Come rivederla
```
git log --oneline develop..HEAD
git diff develop...HEAD -- . ':!docs'
```
1. `app/build.gradle.kts` (fondo): `onVariants` per tutte le varianti tranne debug.
2. `scripts/rilascia.sh`: leggi nell'ordine delle sezioni numerate (argomenti → URL → versioni/archivio → git → build →
   produzione → riepilogo). I controlli stanno tutti prima di qualunque scrittura; la produzione avviene in una cartella
   temporanea, poi spostata; il tag è l'ultima cosa.
3. `UpdateManifestTest.manifestNelFormatoDelloScriptDiRilascio`: il parser vero legge un manifest nel formato dello script.
4. `docs/concetti/ciclo-di-rilascio.md`.

## Verifiche (emulatore, build reali; archivio di prova in una cartella temporanea via `PAINTLAPSE_ARCHIVIO`)
| Caso | Esito |
|---|---|
| `updateManifestUrl` vuoto (gradle.properties) | rifiutato |
| URL `http://…`; URL che finisce con `/` | rifiutati |
| versionCode uguale o minore dell'ultimo archiviato; non numerico; > 2100000000 | rifiutati |
| versionName con spazi o `/`; note vuote | rifiutati |
| working tree sporca; tag già esistente; branch `feature/…` senza `--consenti-branch` | rifiutati, nulla creato |
| URL `https://example.invalid/paintlapse/update.json`, versionCode 11 | OK in 81 s: `apksigner verify` conferma l'impronta `5a1e1279…620c`; sha256 del manifest = `sha256sum` del file; `mapping.txt` presente (53 MB); archivio identico a `rilasci/11/` con permessi 700; tag `v1.0-prova` creato; working tree pulita; `aapt2` legge versionCode 11 / `1.0-prova` |
| Rilancio con lo stesso versionCode | rifiutato (non cresce) |
| `adb install -r rilasci/11/…apk` sopra la release 1 sull'emulatore | `Success`, dati mantenuti: stessa firma, versionCode più alto |
| `scripts/verifica.sh testDebugUnitTest --tests '*UpdateManifestTest'` | OK |
Dopo le correzioni della revisione (archivio di prova, `curl` finto per simulare il manifest online; build reali):
primo rilascio con `--primo-rilascio` e manifest irraggiungibile OK (avviso); senza il flag, manifest irraggiungibile o 404 → rifiutato;
secondo rilascio con versionCode uguale → rifiutato; con URL diverso → rifiutato (con `--cambia-url` passa il controllo URL);
manifest online con versionCode 5 → rifiuta il 3; archivio e tag persi ma manifest online = 1 → rifiuta l'1; solo tag presente → `--primo-rilascio` rifiutato;
secondo rilascio reale (versionCode 2) OK con `url.txt` nell'archivio e URL nel tag; `controlla-pubblicazione.sh`: manifest diverso, APK assente e APK alterato → errore, tutto uguale → OK.
`assembleRelease` con `updateManifestUrl` vuoto: errore; con `-PconsentiUrlVuoto`: OK.
Cancellati a fine verifica: tag di prova, `rilasci/`, archivio di prova. Non provato: `keystore.properties` assente (lo script si ferma
con un errore prima di compilare; non è stato simulato per non toccare il file dei segreti).

**Coerenza con l'aggiornamento (piano: «valutare»).** Non servire `rilasci/<N>/` con un server locale: la release ha nel dex
l'URL https del manifest, quindi non può leggere un server `http://127.0.0.1` (è proprio il motivo dello staging), e rifarla
con un URL locale non proverebbe più l'APK da pubblicare. Quel percorso è già coperto dall'unità 04 con `pubblica-locale.sh`.
Qui si prova ciò che è specifico: manifest coerente col parser, firma, installabilità sopra la build precedente.

## Il giorno della prima installazione
Prima parte, sul PC (nessun rischio per il telefono di lei):
1. (Fatto) Si pubblica nelle **GitHub Releases di `mloru/paintlapse`**, che deve restare **pubblico** e con lo stesso nome:
   se diventa privato o si rinomina, gli aggiornamenti rischiano di fermarsi.
2. (Fatto) In `gradle.properties` `updateManifestUrl=https://github.com/mloru/paintlapse/releases/latest/download/update.json` (l'URL pubblico **definitivo** del file: è dentro l'APK
   e non si cambia senza un nuovo rilascio; lo script lo registra e dal secondo rilascio rifiuta un URL diverso) e committa.
3. Dal branch `master` (o `develop`): `scripts/rilascia.sh --primo-rilascio 1 1.0 "Prima versione"`. Leggi il riepilogo.
   `--primo-rilascio` serve perché il manifest non esiste ancora online (404): senza, lo script si ferma. È accettato solo se
   non esistono tag `v*` né rilasci nell'archivio.
4. Pubblica come stampato dallo script (push del tag, nuova release su GitHub con i due file di `rilasci/1/pubblica/`, mai «pre-release»), poi `scripts/controlla-pubblicazione.sh 1`:
   scarica manifest e APK dall'URL pubblico e verifica che coincidano con `rilasci/1/`.

Seconda parte, sul Samsung di lei (con lei presente o con il suo telefono in mano). **Regola unica: sul suo telefono entra
solo l'APK di `rilasci/<N>/`, con `adb install -r`. Mai «Run» da Android Studio, mai `adb uninstall`.**
5. **Opzioni sviluppatore e Debug USB.** Impostazioni → Informazioni sul telefono → Informazioni sul software → tocca 7 volte
   «Numero build» (chiede il PIN). Poi Impostazioni → Opzioni sviluppatore → attiva «Debug USB». (I nomi dei menu One UI vanno
   controllati sul telefono: possono differire.)
6. **Auto Blocker disattivato, solo per l'installazione.** Impostazioni → Sicurezza e privacy → Blocco automatico (Auto Blocker)
   → disattiva. Con Auto Blocker attivo `adb install` viene bloccato.
7. Collega il telefono al PC; sul telefono compare «Consentire il debug USB?»: spunta «Consenti sempre da questo computer» e conferma.
8. **Un solo dispositivo:** `adb devices` deve elencare una sola riga con `device` (non `unauthorized`). Scollega il Pixel e spegni
   l'emulatore; in alternativa `adb -s <seriale> install -r …` con il seriale del Samsung.
9. Installa: `adb install -r rilasci/1/paintlapse-1.0.apk`. Deve rispondere `Success`.
   - **Se risponde `INSTALL_FAILED_UPDATE_INCOMPATIBLE`: fermati.** C'è già sul telefono una build firmata con un'altra chiave
     (debug, staging o altro). L'unica via è disinstallarla, ma **cancella tutti i dati di PaintLapse** (quadri e foto, senza
     recupero): non farlo, e non accettare mai «disinstalla e riprova» di Android Studio. Annota l'errore e chiedi.
   - `INSTALL_FAILED_VERSION_DOWNGRADE`: c'è una versione più nuova; stessa regola, fermati.
10. Apri PaintLapse una volta sul telefono: deve partire e mostrare la lista vuota.
11. **Primo aggiornamento automatico.** Dopo un'installazione via ADB Android non considera ADB un «installatore di fiducia»:
    al primo aggiornamento l'app chiede il permesso «Installa app sconosciute» (si apre la schermata di sistema: lei attiva
    «Consenti da questa origine» per PaintLapse) e può chiedere una conferma di installazione; dai successivi in poi nessuna
    richiesta. Va provato sul Samsung (vedi «Serve Mirko», unità 05).
12. **Auto Blocker dopo l'installazione:** se lo riattivi, ogni aggiornamento automatico verrà bloccato (l'app lo segnala).
    Se riattivarlo o no è la decisione aperta in `docs/BACKLOG.md` → «Serve Mirko»: non decidere in autonomia.
13. **Disattiva il Debug USB** (Opzioni sviluppatore) e scollega il telefono.
14. Backup: la cartella `~/paintlapse-rilasci/` insieme alla chiave (contiene i `mapping.txt`).

**Rilasci successivi:** `scripts/rilascia.sh <N> <versionName> "<note>"` con versionCode più alto (`2`, `3`…), pubblica,
`scripts/controlla-pubblicazione.sh <N>`. Il telefono lo scarica da solo **se** Auto Blocker è disattivato e il permesso «Installa
app sconosciute» è stato concesso (punti 11-12); il worker gira al massimo ogni 24 h e solo con wifi, l'apertura dell'app controlla subito.

## Cosa controlla lo script contro i rilasci sbagliati
- **versionCode:** deve superare il massimo tra archivio privato, tag `v*` (il messaggio contiene «versionCode N») e manifest
  pubblicato, letto con `curl` dall'URL. Se il manifest non è leggibile (rete, 404) lo script **si ferma**: mai un salto silenzioso.
  Solo `--primo-rilascio` lo ammette, e solo se non esistono né tag né archivio (e il manifest online, se risponde, non esiste).
  Perché: un telefono ignora in silenzio ogni manifest ≤ alla versione installata; riusare un numero blocca gli aggiornamenti.
- **URL del manifest:** registrato in `rilasci/<N>/url.txt`, nell'archivio e nel messaggio del tag. Dal secondo rilascio un URL
  diverso è rifiutato; `--cambia-url` lo ammette (con avviso: i telefoni già installati continueranno a leggere il vecchio URL).
  `--url` diverso da `gradle.properties` vale solo con `--consenti-branch` (prove).
- **Limiti:** versionCode ≤ 2100000000 (massimo di Android); `PAINTLAPSE_ARCHIVIO` deve essere un percorso assoluto, la
  cartella base è creata con permessi 700.
- **Release a mano con URL vuoto:** `assembleRelease` senza `updateManifestUrl` ora **fallisce** (APK con la firma giusta ma
  che non si aggiornerebbe mai). Per i controlli di sviluppo: `scripts/verifica.sh assembleRelease -PconsentiUrlVuoto`.

## Decisioni prese in autonomia
- **`--url` e `--consenti-branch`** (non nel piano). `--url` permette di provare lo script senza modificare `gradle.properties`;
  `--consenti-branch` serve a provarlo da un branch di lavoro. Alternativa scartata: variabili d'ambiente (meno visibili).
- **`updateManifestUrl` è l'URL del file manifest**, non solo la cartella: l'`apkUrl` è `<cartella>/paintlapse-<versionName>.apk`
  (assoluto, mai relativo). Il file pubblicato si chiama come l'ultimo segmento dell'URL.
- **Archivio configurabile** con `PAINTLAPSE_ARCHIVIO` (default `~/paintlapse-rilasci`), così le prove non lasciano nulla nella home.
- **Il versionCode cresce rispetto a tre fonti** (archivio, tag, manifest online) e il controllo di rete non si salta: se l'archivio
  va perso, il manifest pubblicato e i tag lo ricordano. Alternativa scartata: opzione `--offline` per saltare il controllo.
- **Rifiuta invece di sovrascrivere** `rilasci/<N>` e l'archivio esistenti: un rilascio già prodotto non si rifà con lo stesso numero.
- **Controllo in più:** l'URL del manifest deve comparire nel dex dell'APK (altrimenti la build ignorerebbe `-PupdateManifestUrl`).
- Il piano diceva `scripts/verifica.sh` e `assembleRelease`: sono due build separate (la prima, debug+lint+test, non porta i `-P`).

## Concetti
[ciclo-di-rilascio.md](../../concetti/ciclo-di-rilascio.md) (nuovo), [firma-apk.md](../../concetti/firma-apk.md),
[build-debug-release-r8.md](../../concetti/build-debug-release-r8.md), [build-type-staging.md](../../concetti/build-type-staging.md).
