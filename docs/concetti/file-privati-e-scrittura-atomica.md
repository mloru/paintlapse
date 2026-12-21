# File privati e scrittura atomica

## `filesDir` e `cacheDir`
Ogni app ha una cartella **privata**, `/data/data/<applicationId>/`, leggibile solo dall'app (e da `adb run-as` sulle build
debug). Due sottocartelle contano:
- `filesDir` (`files/`): dati veri dell'utente. Android non li tocca; spariscono solo disinstallando. Qui stanno le foto
  (`files/paintings/<id>/<timestamp>.jpg`): `Session.originalPath` è il path **relativo** a `filesDir`, così non si rompe se
  la cartella cambia.
- `cacheDir` (`cache/`): roba ricreabile. Android può svuotarla se manca spazio. Qui sta il JPEG grezzo di CameraX
  (`cache/scatti/<uuid>.jpg`), che dura il tempo di ridurlo.
Paragone PHP: `storage/app` (dati) contro `storage/framework/cache` (che si può cancellare), ma privati per app, non per sito.

## Perché scrivere in due tempi
Se il processo muore a metà di `compress()`, un `.jpg` troncato nella cartella finale sembrerebbe una foto valida. Quindi:
1. si scrive `<nome>.jpg.tmp` nella **stessa cartella** (stesso file system);
2. `fd.sync()` forza i byte su disco (`fsync`);
3. `Files.move(tmp, finale, ATOMIC_MOVE)` = `rename(2)`: il nome finale compare intero o non compare;
4. solo dopo si scrive il record nel database (`addSession`, in transazione). Se il database fallisce, si cancella il file.
Paragone PHP: `file_put_contents("x.tmp")` + `rename("x.tmp", "x")`, il modo classico per non servire mai un file a metà.

## Cosa può restare e come si pulisce
- Processo ucciso tra scrittura e rename → un `.tmp`. All'avvio `ShotSaver.cleanUp()` cancella i `.tmp` più vecchi di 10 minuti
  (uno più giovane potrebbe essere un salvataggio in corso) e tutto `cache/scatti/`.
- Processo ucciso tra rename e commit → un `.jpg` senza record. Innocuo, e **non si cancella mai**: un bug nel confronto
  con il database butterebbe via foto vere.

## Ispezionare da fuori
`scripts/foto.sh [NN]` (solo build debug, solo emulatore/dispositivi di sviluppo) elenca i file con `run-as`, segnala i `.tmp`
e copia l'ultima foto in `verifiche/NN/`. Sulle build release `run-as` non funziona: lì si vede solo il conteggio in lista.
