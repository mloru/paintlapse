# applicationId definitivo e chiave di firma

## applicationId
È l'identità dell'app su Android: `it.mirkolorusso.paintlapse`. Non è il nome visualizzato
(quello è `app_name`, "PaintLapse") né il `namespace` del codice (che serve a generare la classe `R`).
Come il nome del pacchetto Composer `vendor/nome`: se lo cambi, per Android è **un'altra app**.

Conseguenze di un cambio dopo la consegna: l'app nuova si installa *accanto* alla vecchia, senza
dati e senza ereditare gli aggiornamenti automatici.

## Perché insieme alla chiave
Android riconosce "la stessa app" da `applicationId` **e** firma. Cambiarne una qualsiasi rompe
la catena degli aggiornamenti (vedi [firma-apk.md](firma-apk.md)). L'aggiornamento automatico
della feature 0 (`PackageInstaller`) ha lo stesso vincolo.

## Cosa fare
- Mai cambiare `applicationId` dopo la prima installazione su
  telefono di lei.
- Tenere due copie del `.jks` e la password nel password manager (vedi la sezione "Backup della
  chiave" nel README dell'unità 01).
- La build installata sul telefono di lei è firmata con la chiave di release **fin dal primo giorno**:
  la build debug (chiave diversa) non si può aggiornare con una release e viceversa, serve
  disinstallare. Sull'emulatore è normale farlo; sul telefono di lei no.

## Perché serve anche all'aggiornamento (unità 04)
L'auto-aggiornamento confronta pacchetto e certificati: con un `applicationId` o una chiave diversi l'APK nuovo è, per
il sistema, un'altra app e viene rifiutato. Staging e release condividono id e chiave apposta: per questo un `versionCode`
di prova troppo alto può bloccare la release (downgrade).
