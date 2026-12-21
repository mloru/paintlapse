# Ciclo di rilascio

## Il paragone con un deploy versionato
In Laravel: `git tag v1.4.0`, build dell'artefatto, upload sul server, file `VERSION` o `composer.json`
che dice cosa c'è in produzione. Qui l'artefatto è un APK, il "server" è un repository GitHub pubblico
e il telefono di lei fa polling di un file JSON (il **manifest**).

`scripts/rilascia.sh <versionCode> <versionName> "<note>"` fa tutto **tranne** pubblicare:
1. controlli (argomenti, URL https, versione che cresce, working tree pulita, branch `master`/`develop`, tag libero);
2. build di release con `-PversionCode`, `-PversionName`, `-PupdateManifestUrl`;
3. controlli sull'APK (firma con l'impronta attesa, URL del manifest presente nel dex, classi accessibili);
4. cartella `rilasci/<versionCode>/` (APK, `manifest.json`, `mapping.txt`) e copia in `~/paintlapse-rilasci/<versionCode>/`;
5. tag git annotato `v<versionName>`, solo in locale;
6. stampa dei comandi di pubblicazione (`cp`, `git push` nel repository dei rilasci) che esegue Mirko.

## `versionCode` contro `versionName`
- `versionCode`: intero **che deve solo crescere**; è ciò che Android (e il nostro manifest) confrontano per
  decidere «è più nuova?». Come il numero di migrazione, non come il tag. Android rifiuta un `versionCode` più basso
  o uguale a quello installato.
- `versionName`: stringa per gli umani (`1.0`, `1.1`), non confrontata da nessuno. Finisce nel nome del file e nel tag.
Non c'è nessuna regola che li leghi: lo script chiede entrambi e rifiuta un `versionCode` ≤ all'ultimo archiviato.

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
