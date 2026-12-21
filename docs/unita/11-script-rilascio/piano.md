# Unità 11 — script di rilascio

## Obiettivo
Uno script `scripts/rilascia.sh` che prepara in locale tutto il necessario per pubblicare una versione:
APK release firmato, manifest JSON e archivio privato. Non pubblica nulla: la pubblicazione nel repository
GitHub dei rilasci è un'azione verso l'esterno e la fa Mirko, con i comandi che lo script stampa.

## Decisioni
- **Parametri:** `rilascia.sh <versionCode> <versionName> "<note>"`. L'URL di base dei rilasci si legge
  da `updateManifestUrl` (gradle.properties o `-P`): se è vuoto o non è https, lo script si ferma.
- **Versioni:** il versionCode della release deve crescere. È passato a Gradle con una property (estendere
  il meccanismo `-PversionCode` di staging anche alla release, senza toccare il default per gli sviluppatori).
  Lo script rifiuta un versionCode ≤ all'ultimo archiviato.
- **Controlli prima di produrre:**
  - working tree pulita;
  - branch `master` o `develop`, con un avviso se è `develop`;
  - `scripts/verifica.sh` e `assembleRelease`;
  - `controlla-dex.sh` e `controlla-schema.sh`;
  - firma con l'impronta attesa (quella del README 01), verificata con `apksigner`.
- **Output in `rilasci/<versionCode>/`** (cartella esclusa da git):
  - `paintlapse-<versionName>.apk`;
  - `manifest.json` con `versionCode`, `versionName`, `apkUrl` (URL di base + nome file), `sha256`, `notes`;
  - `mapping.txt`, da conservare privato.
- **Archivio privato:** anche una copia in `~/paintlapse-rilasci/<versionCode>/` (APK, manifest, mapping),
  fuori dal repository. Mirko deve includerla nei backup insieme alla chiave.
- **Tag git annotato** `v<versionName>` creato in locale, senza push.
- **Stampa finale:** i passi per pubblicare (copiare APK e manifest nel repository dei rilasci, commit e push)
  e per la prima installazione via adb (`adb install -r`, solo release).
- **Il manifest è coerente con il parser dell'app:** stessi nomi di campo e stesso formato (`UpdateManifest`
  nell'unità 04). Un test JVM, o lo script stesso, verifica il manifest generato con lo stesso parser, se è semplice.

## Verifica
- URL vuoto → rifiuto. URL `http://` → rifiuto.
- versionCode non crescente → rifiuto.
- Working tree sporca → rifiuto.
- Con un URL https di prova (`https://example.invalid/paintlapse`):
  - APK firmato con l'impronta giusta;
  - lo sha256 del manifest coincide con il file;
  - `mapping.txt` presente;
  - archivio creato;
  - tag creato. Cancellare il tag di prova e le cartelle di prova a fine verifica.
- Coerenza con l'aggiornamento: servire `rilasci/<N>/` con `pubblica-locale.sh` o un server locale, e installare
  sopra una build precedente sull'emulatore. Valutare se è fattibile senza duplicare `pubblica-locale.sh`.

## Concetti per il README
Ciclo di rilascio (paragone con un deploy versionato), `versionCode` contro `versionName`, perché si conserva
`mapping.txt`, cosa fare il giorno della prima installazione sul telefono di lei.
