# Prossimi passi (per Mirko)

Riepilogo del 21 dicembre 2026, in ordine di priorità. L'elenco completo e aggiornato è in
[BACKLOG.md](BACKLOG.md), sezione "Serve Mirko".

## 1. Backup della chiave (da completare)
Oggi `.jks` e `keystore.properties` sono solo su Google Drive, insieme.
- Fai una seconda copia di `~/keystores/paintlapse-release.jks` fuori da Drive, su una chiavetta o
  come allegato nel password manager.
- Metti nel password manager la password (`storePassword` in `keystore.properties`, uguale a
  `keyPassword`) e l'alias `paintlapse`.
- Poi togli `keystore.properties` da Drive, oppure mettilo in un archivio cifrato.
- Per verificare una copia, `sha256sum` deve dare
  `ba23c723154aa40a22e3ac57a7f20337a4e95945b56af2119e3342c31545b5bb`.
- Dopo il primo rilascio, salva anche `~/paintlapse-rilasci/` (contiene i `mapping.txt`).

## 2. Prove sul Pixel
**Preparazione**
- Attiva il Debug USB e collega il Pixel.
- Scrivi il seriale (lo trovi con `adb devices`) in `scripts/dispositivi-sviluppo.txt`. Il modello
  è nel file `.esempio`.
- Apri una sessione nuova di Claude Code e scrivi: "proviamo l'app sul Pixel, leggi
  `docs/BACKLOG.md`".

**Cosa verifichiamo**
- Risoluzione del sensore, foto ridotte a 2000 px, tempi di scatto.
- Anteprima e foto con lo stesso campo visivo (log `PaintLapseCamera`), cioè l'overlay allineato.
- Il blocco AE/AWB funziona, e il costo del blocco prima di "Scatta".
- Uno scatto con la build release.
- Tastiera italiana: accenti e apostrofi nel titolo, e se la tastiera si apre da sola nel dialog.

**I 20 scatti** (criterio della feature 1 e set di test per la feature 2)
- Usa un quadro già finito che non cambia: va benissimo.
- Circa 15 scatti come li farebbe lei: overlay al 40%, a mano libera, senza impegnarti troppo.
- Circa 5 scatti volutamente imprecisi: 2 inclinati di 10–15° (da sinistra e dall'alto),
  1 più vicino, 1 più lontano, 1 con il telefono leggermente ruotato.
- Sempre il quadro intero con un po' di margine, e mai oltre 20–25° di inclinazione.
- **Luce:** usa la stanza così com'è. Fai la maggior parte degli scatti con le lampade puntate e
  vicine come le mette lei, e qualche scatto con la lampada inclinata, in modo che non si rifletta
  nell'obiettivo. Se puoi, alterna luce migliore e peggiore.
- Tieni fermo il telefono un attimo dopo il tocco di "Scatta".
- Alla fine copiamo le foto in `testdata/` con `scripts/foto.sh` (cartella esclusa da git).

## 3. Criterio della feature 0 (prova generale di Natale)
- Crea il repository GitHub pubblico per i rilasci.
- Scrivi l'URL del manifest in `updateManifestUrl` (`gradle.properties`).
- Sul Pixel: `scripts/rilascia.sh 1 …` con `--primo-rilascio`, pubblichi, `adb install -r`.
  Poi `scripts/rilascia.sh 2 …`, pubblichi, e il Pixel deve aggiornarsi da solo.
- Annota se il primo aggiornamento chiede conferma.

## 4. Decisione su Auto Blocker del Samsung
Se lei lo tiene attivo, ogni aggiornamento automatico viene bloccato (l'app lo segnala).
Puoi lasciarlo spento, oppure spegnerlo a ogni aggiornamento. Sul Samsung controlla anche i nomi
dei menu scritti nei testi dell'app, che sono scritti a memoria.

## 5. Giorno della prima installazione sul telefono di lei
Segui il [README dell'unità 11](unita/11-script-rilascio/README.md). Le regole da non dimenticare:
- **Sul telefono di lei solo la release di `rilasci/<N>/`, con `adb install -r`.**
- Mai Android Studio, mai `adb uninstall`, mai "Cancella dati": cancellerebbero tutte le foto di
  PaintLapse senza possibilità di recupero.
- Se compare `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, fermati e non disinstallare.
- Auto Blocker va spento temporaneamente. A fine giornata spegni il Debug USB.

## 6. Senza urgenza
- **Revisione:** rivedi le unità (`git log --first-parent --oneline develop`, poi i README in
  `docs/unita/`) e fai il merge di `develop` in `master`.
- **Feature 2:** quando la si progetta, decidi se normalizzare la luce sempre. Il blocco AE/AWB
  non rende confrontabili sessioni diverse, e le lampade vicine complicano il confronto.
