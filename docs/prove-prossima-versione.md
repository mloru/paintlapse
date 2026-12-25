# Prove prima di pubblicare la prossima versione

L'ultima versione pubblicata è la 1.3.1 (versionCode 6). La prossima sarà la 1.4.0 (versionCode 7), ma prende il numero solo al rilascio.

Quando Mirko dice di pubblicare, Claude gli propone queste prove e pubblica solo dopo il suo ok. Ogni unità nuova aggiunge qui le sue.
I passi tecnici del rilascio sono in `scripts/README.md` (`rilascia.sh`).

## 1. Sull'emulatore, prima di tutto: disinstallare e recuperare
La prova più importante: se il ripristino ha un difetto, si perdono le foto. Claude prepara emulatore e quadri di prova; **la disinstallazione la fa Mirko**.
**Fatta il 25/12/2026, riuscita.** Android chiede se conservare i dati (risposto no). Recuperati 2 quadri e 12 foto, identiche byte per byte, con date, stato
«finito» e link; la copia è rimasta intatta.

**Rifatta lo stesso giorno con gli zip, uno per quadro: riuscita**, di nuovo 12 foto identiche. Da rifare solo se cambia `backup/`.

## 2. Sul Pixel
**Fatte da Mirko il 25/12/2026: «provato tutto, sembra tutto ok».**
**Mai disinstallare l'app dal Pixel.** Le eliminazioni si provano solo su un quadro creato apposta.
- [x] Dopo l'aggiornamento quadri e foto ci sono ancora tutti.
- [ ] L'aggiornamento si installa senza toccare niente? (criterio della feature 0, ancora aperto) Non provato: la 1.4.0 è stata installata via cavo. Alla prossima versione.
- [x] Al primo avvio compare in basso il banner con «Novità» e «Ho capito»; chiuso in un modo o nell'altro, non torna. ⋮ → «Novità» elenca tutte le versioni.
- [x] Icona nuova nella schermata principale, anche con le icone a tema.
- [x] Quadro di prova: promemoria della tela bianca quando si dà il nome e nella fotocamera; due foto; eliminarne una; rinominare; segnare finito e
  tornare indietro; eliminare il quadro.
- [x] Video con «Data sulle foto»: scegliere i due colori col dito, togliere il bordo, combinare gli stili; l'anteprima corrisponde al video, anche salvato nella galleria.
- [x] Scheda del quadro (⋮ → «Scheda»): trascinare la linea tra prima e dopo; i colori somigliano a quelli del quadro? Condividere la cartolina su WhatsApp.
- [x] Nella scheda, «Modifica»: calendario in italiano, date salvate; incollare il link di un kit e aprirlo con «Apri la pagina del kit».
- [x] ⋮ → «Backup/ripristino»: scegliere una cartella di Documenti. Nella cartella c'è uno zip per quadro.

## 3. Sull'A25, dopo l'aggiornamento
- [ ] Quadri e foto ci sono ancora; scegliere con lei la cartella della copia di sicurezza.
- [ ] Carattere «A mano» della data: si legge bene? (sul Samsung può essere diverso)
