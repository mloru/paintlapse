# Prove prima di pubblicare la prossima versione

Le parti 1 e 2 sono quelle della versione in preparazione. Dopo la pubblicazione si svuotano e si riscrivono.

Quando Mirko dice di pubblicare, Claude gli propone queste prove e pubblica solo dopo il suo ok. Ogni unità nuova aggiunge qui le sue.
I passi tecnici del rilascio sono in `scripts/README.md` (`rilascia.sh`).

## 1. Sull'emulatore: disinstallare e recuperare
Va rifatta perché è cambiato `backup/`: ora il recupero è un quadro alla volta. Claude prepara emulatore e quadri di prova; **la disinstallazione la fa Mirko**.
- [ ] Recupero completo: stessi quadri, stesse foto, date e stato.
- [ ] Recupero interrotto a metà (chiudere l'app) e rifatto: nessun quadro doppio.

(Con la versione precedente la prova era riuscita il 25/12/2026, due volte.)

## 2. Sul Pixel
**Mai disinstallare l'app dal Pixel.** Le eliminazioni si provano solo su un quadro creato apposta.
- [ ] Dopo l'aggiornamento quadri e foto ci sono ancora tutti.
- [ ] ⋮ → «Aggiornamenti» con un aggiornamento pronto: c'è «Installa ora» e non «Controlla ora»; in modalità aereo «Installa ora» dice che forse manca la rete, e il
  pulsante resta.
- [ ] «Novità» prima di installare: **solo dall'aggiornamento successivo**, perché serve già la versione nuova dell'app.
- [ ] Quadro di prova: una foto venuta bene, poi una storta tenuta con «Va bene così». Alla terza, in trasparenza c'è la prima.
- [ ] «Video» di un quadro con luci diverse, con «Uniforma la luce» acceso e poi spento: la differenza si vede, la tela non si sposta.
- [ ] Quadro di prova con 4 o più foto, una con l'ombra della mano (non l'ultima): nel video l'ombra non c'è, nemmeno il contorno, e la pittura è intatta. Segnare i secondi
  che impiega «Crea il video».
- [ ] Fotografa la tela con l'ombra netta di un oggetto sopra: la foto viene accettata e in «Foto» la tela non si sposta.
- [ ] Scatta una foto e apri subito «Video»: finché la sistema «Crea il video» è spento, poi si riaccende da solo e nel video la foto c'è.

## 2b. Sul Pixel, per la 1.5.0 (dopo la pubblicazione)
- [ ] L'aggiornamento dalla 1.4.0 si installa senza toccare niente?
- [ ] Quadro nuovo di prova, prima foto con il telefono in orizzontale, girato a destra e poi a sinistra: in «Foto» si vede dritta?
- [ ] Quadro già fatto: «Ruota» in «Foto» e in «Video»; video con la data.

## 3. Sull'A25, dopo l'aggiornamento
- [ ] Quadri e foto ci sono ancora; scegliere con lei la cartella della copia di sicurezza.
- [ ] Quadro in corso con foto in orizzontale: «Foto» → «Ruota» finché è dritto.
- [ ] Carattere «A mano» della data: si legge bene? (sul Samsung può essere diverso)
