# Prove prima di pubblicare la prossima versione

Le parti 1 e 2 sono quelle della versione in preparazione. Dopo la pubblicazione si svuotano e si riscrivono.

Quando Mirko dice di pubblicare, Claude gli propone queste prove e pubblica solo dopo il suo ok. Ogni unità nuova aggiunge qui le sue.
I passi tecnici del rilascio sono in `scripts/README.md` (`rilascia.sh`).

## 1. Sull'emulatore: fatte il 27/12/2026
Con la build ottimizzata e firmata (`staging`, come la release ma con il server degli aggiornamenti sul PC), su emulatori creati vuoti. Tutte riuscite.
- [x] **Aggiornamento 1.5.0 → nuova**, da solo, con 30 foto dentro e l'allineamento in corso: foto originali identiche, allineamento ripreso.
- [x] **Aggiornamento nuova → successiva**, con il codice degli aggiornamenti cambiato: da solo, uscendo dall'app.
- [x] **Build ottimizzata:** scatto, foto che non si allinea, foto guida (resta l'ultima buona), video con le ombre tolte.
- [x] **Recupero della copia su un'app appena installata** (al posto di «disinstalla e recupera»: per l'app è la stessa situazione, senza cancellare niente).
  Chiusa a metà, due quadri su tre erano tornati interi; rifatto, tre quadri e 21 foto identici agli originali, nessun doppione.

## 2. Sul Pixel, prima di pubblicare (deciso da Mirko, 27/12/2026)
Build di prova `verifiche/pixel/paintlapse-prova.apk`: release vera, firmata, con **versionCode 8 come la 1.5.0**. Così, quando si pubblica la 9, il Pixel la
trova e si prova anche l'aggiornamento. Si installa solo con `adb install -r`. **Mai disinstallare l'app dal Pixel**: se la firma non combacia ci si ferma.
Le eliminazioni si provano solo su un quadro creato apposta.
- [x] Dopo l'installazione quadri e foto ci sono ancora tutti. **Sì (27/12).**
- [ ] (Solo dopo la pubblicazione) ⋮ → «Aggiornamenti» con un aggiornamento pronto: c'è «Installa ora» e non «Controlla ora»; in modalità aereo «Installa ora» dice che forse manca la rete, e il
  pulsante resta.
- [ ] «Novità» prima di installare: **solo dall'aggiornamento successivo**, perché serve già la versione nuova dell'app.
- [x] Quadro di prova: una foto venuta bene, poi una storta tenuta con «Va bene così». Alla terza, in trasparenza c'è la prima. **Sì (27/12).**
- [ ] «Video» di un quadro con luci diverse, con «Uniforma la luce» acceso e poi spento: la differenza si vede, la tela non si sposta.
- [x] Quadro di prova con 4 o più foto, una con l'ombra della mano (non l'ultima): nel video l'ombra non c'è, nemmeno il contorno, e la pittura è intatta. Segnare i secondi
  che impiega «Crea il video». **Provato con l'ombra del morsetto invece della mano: corretta e riprovata, 4-4,5 s per 8 foto (27/12).**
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
