# Auto Backup e trasferimento tra dispositivi

## Cos'è
Android può salvare i dati privati di un'app (file, database, preferenze) nel **cloud Google**
(Auto Backup) e ripristinarli su un telefono nuovo. È comodo per tutti, ma per PaintLapse il
vincolo è "tutto in locale": le foto dei quadri non devono finire su server di terzi.

Paragone: è come se `storage/app` di un'app Laravel venisse copiato di notte su un bucket che
non hai scelto tu, di default, solo perché il framework ha un'opzione attiva.

## Cosa abbiamo fatto
In `AndroidManifest.xml`:
- `android:allowBackup="false"`: disattiva il backup su cloud; il trasferimento tra dispositivi (D2D) resta possibile.
- Rimosso `fullBackupContent` (e il file `backup_rules.xml`): è il vecchio meccanismo, valido
  solo fino ad Android 11; con minSdk 36 non serve.
- `android:dataExtractionRules="@xml/data_extraction_rules"`: il meccanismo moderno (Android 12+).

In `res/xml/data_extraction_rules.xml`:
- `<cloud-backup>` con `<exclude>` su **ogni dominio** (`root`, `file`, `database`, `sharedpref`,
  `external`). Attenzione: un `<cloud-backup>` vuoto significa "includi tutto", non "niente".
- Nessun `<device-transfer>`: resta il comportamento predefinito.

## Trasferimento tra dispositivi (D2D)
Quando si configura un telefono nuovo con cavo o Wi-Fi diretto, Android può copiare le app
con i dati dal vecchio al nuovo, **senza cloud**. Lo lasciamo possibile, ma:
- non è un piano di migrazione affidabile (dipende dal produttore, dalla procedura di setup,
  dal fatto che la nuova installazione abbia la stessa firma);
- in BACKLOG c'è l'idea futura "esporta/importa archivio dei quadri", che sarebbe la via sicura
  (come `mysqldump` + restore invece di sperare in uno snapshot della VM).

## Come verificare
`adb shell dumpsys package it.mirkolorusso.paintlapse | grep flags=`: nell'elenco dei flag
non deve comparire `ALLOW_BACKUP`.
