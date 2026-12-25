# Prove prima di pubblicare la prossima versione

L'ultima versione pubblicata è la 1.3.1 (versionCode 6). La prossima sarà la 1.4.0 (versionCode 7), ma prende il numero solo al rilascio.

Quando Mirko dice di pubblicare, Claude gli propone queste prove e pubblica solo dopo il suo ok. Ogni unità nuova aggiunge qui le sue.
I passi tecnici del rilascio sono in `scripts/README.md` (`rilascia.sh`).

## 1. Sull'emulatore, prima di tutto: disinstallare e recuperare
La prova più importante: se il ripristino ha un difetto, si perdono le foto. Claude prepara emulatore e quadri di prova; **la disinstallazione la fa Mirko**.
- [ ] ⋮ → «Copia di sicurezza» → scegliere la cartella; compare la copia fatta.
- [ ] Disinstallare l'app dall'emulatore. Guardare se Android chiede di conservare i dati (`hasFragileUserData`): **non** conservarli.
- [ ] Reinstallare, scegliere la stessa cartella, «Ripristina»: tornano quadri, foto, date, link e stato «finito».
- [ ] Scattare una foto nuova: la copia riparte da sola.

## 2. Sul Pixel
**Mai disinstallare l'app dal Pixel.** Le eliminazioni si provano solo su un quadro creato apposta.
- [ ] Dopo l'aggiornamento quadri e foto ci sono ancora tutti.
- [ ] L'aggiornamento si installa senza toccare niente? (criterio della feature 0, ancora aperto)
- [ ] Al primo avvio compare «Che cosa c'è di nuovo» con la versione e la data giuste; chiuso, non torna. ⋮ → «Novità» elenca tutte le versioni.
- [ ] Icona nuova nella schermata principale, anche con le icone a tema.
- [ ] Quadro di prova: promemoria della tela bianca quando si dà il nome e nella fotocamera; due foto; eliminarne una; rinominare; segnare finito e
  tornare indietro; eliminare il quadro.
- [ ] Video con «Data sulle foto»: scegliere i due colori col dito, togliere il bordo, combinare gli stili; l'anteprima corrisponde al video, anche salvato nella galleria.
- [ ] Scheda del quadro (⋮ → «Scheda»): trascinare la linea tra prima e dopo; i colori somigliano a quelli del quadro? Condividere la cartolina su WhatsApp.
- [ ] Nella scheda, «Modifica»: calendario in italiano, date salvate; incollare il link di un kit e aprirlo con «Apri la pagina del kit».
- [ ] Copia di sicurezza in una cartella di Documenti. Guardare se nella galleria compaiono file `.copia` (non dovrebbero).

## 3. Sull'A25, dopo l'aggiornamento
- [ ] Quadri e foto ci sono ancora; scegliere con lei la cartella della copia di sicurezza.
- [ ] Carattere «A mano» della data: si legge bene? (sul Samsung può essere diverso)
- [ ] Nella galleria Samsung non compaiono i file `.copia`.
