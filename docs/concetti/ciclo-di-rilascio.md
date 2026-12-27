# Ciclo di rilascio

## Il paragone con un deploy versionato
In Laravel: `git tag v1.4.0`, build dell'artefatto, upload sul server, file `VERSION` o `composer.json`
che dice cosa c'è in produzione. Qui l'artefatto è un APK, il "server" è un repository GitHub pubblico
e il telefono di lei fa polling di un file JSON (il **manifest**).

`scripts/rilascia.sh <versionCode> <versionName> "<note>"` fa tutto **tranne** pubblicare:
1. controlli (argomenti, URL https e uguale a quello dell'ultimo rilascio, versione che cresce rispetto ad archivio, tag e manifest online, working tree pulita, branch `master` (`develop` solo con `--da-develop`), tag libero);
2. build di release con `-PversionCode`, `-PversionName`, `-PupdateManifestUrl`;
3. controlli sull'APK (firma con l'impronta attesa, URL del manifest presente nel dex, classi accessibili);
4. cartella `rilasci/<versionCode>/` (APK, `manifest.json`, `mapping.txt`, `url.txt`) e copia in `~/paintlapse-rilasci/<versionCode>/`;
5. tag git annotato `v<versionName>` (nel messaggio versionCode e URL), solo in locale; va pushato: è una delle tre memorie dei rilasci;
6. stampa dei comandi di pubblicazione (`cp`, `git push` nel repository dei rilasci) che esegue Mirko; poi `scripts/controlla-pubblicazione.sh <N>` verifica che online ci sia lo stesso manifest e lo stesso APK.

## `versionCode` contro `versionName`
- `versionCode`: intero **che deve solo crescere**; è ciò che Android (e il nostro manifest) confrontano per
  decidere «è più nuova?». Come il numero di migrazione, non come il tag. Android rifiuta un `versionCode` più basso
  o uguale a quello installato.
- `versionName`: stringa per gli umani (`1.0`, `1.1`), non confrontata da nessuno. Finisce nel nome del file e nel tag.
Non c'è nessuna regola che li leghi: lo script chiede entrambi e rifiuta un `versionCode` ≤ al massimo tra archivio,
tag e manifest pubblicato. Tre fonti perché ognuna può andare persa (archivio cancellato, clone nuovo): un numero
riusato fa ignorare in silenzio ogni aggiornamento, e lei resterebbe senza novità senza che nessuno se ne accorga.

## L'URL del manifest è per sempre
È scritto dentro l'APK installato: il telefono legge sempre quello. Se cambia (refuso corretto, repository rinominato) e
pubblichi al nuovo indirizzo, i telefoni già installati non lo vedranno mai. Per questo lo script lo registra ad ogni
rilascio (`url.txt`, archivio, tag) e dal secondo in poi rifiuta un URL diverso; `--cambia-url` esiste solo per il caso consapevole
(poi bisogna tenere vivo anche il vecchio manifest). Come l'URL di un webhook già configurato presso terzi.

## Perché si conserva `mapping.txt`
R8 rinomina le classi (`a.b.c`): uno stack trace dalla release è illeggibile. `mapping.txt` è la tabella
vecchio nome → nuovo nome, **diversa per ogni build**: senza quello della versione che gira sul telefono di lei,
un crash non si decifra più. È come tenere le source map di un bundle JS minificato. Non va nel repository pubblico
dei rilasci (rivela la struttura del codice, e pesa ~50 MB): sta nell'archivio privato, che va incluso nei backup.

## Perché l'archivio è fuori dal repository
`rilasci/` è in `.gitignore`; `~/paintlapse-rilasci/` è l'archivio durevole. Se il repository viene riclonato o
la cartella `rilasci/` ripulita, l'archivio contiene ancora l'APK esatto e il `mapping.txt` di ogni versione data a lei.

## Il manifest e il parser dell'app
Campi: `versionCode`, `versionName`, `apkUrl`, `sha256`, `notes` (`UpdateManifest` in `update/UpdateManifest.kt`).
`apkUrl` è assoluto e sta nella stessa cartella del manifest. Lo script ricontrolla il JSON con le stesse regole di
`parseManifest()`; un test JVM (`UpdateManifestTest`) fa leggere al parser vero un manifest nel formato dello script.
