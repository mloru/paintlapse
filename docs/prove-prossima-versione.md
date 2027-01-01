# Prove prima di pubblicare la prossima versione

La parte 1 è della versione in preparazione. Dopo la pubblicazione si svuota e si riscrive.

Quando Mirko dice di pubblicare, Claude gli propone queste prove e pubblica solo dopo il suo ok. Ogni unità nuova aggiunge qui le sue.
I passi tecnici del rilascio sono in `scripts/README.md` (`rilascia.sh`).

## 1. Prossima versione
Ogni unità nuova aggiunge qui le sue prove.
- [ ] «Cambia ritmo»: un video lento e uno «Su misura»; uscendo e rientrando la scelta resta.
- [ ] Il video del maiale rifatto: colori più vivi, niente striscia in basso, muso che non sbiadisce nelle foto in mezzo. Quanti secondi impiega sull'A25?
- [x] (01/01/2027, Pixel: 10,2 s il primo, 3,5 s il secondo, 10 foto) «Regola» sotto «Uniforma la luce»: due video con livelli diversi, salvati nella galleria e confrontati. Il secondo è molto più rapido del primo?
- [x] (01/01/2027, Pixel) «Scegli foto per foto»: quanto ci mette la prima volta, e quanto la foto a cambiare quando sposti un cursore. Cambia una foto sola, fai il video, poi cambiala ancora e rifallo.
- [x] (01/01/2027, Pixel) Dopo l'aggiornamento dalla 1.7.0 quadri, foto e date ci sono ancora (il database cambia forma: tre colonne in più).
- [ ] Prima foto di un quadro già dipinto: nessun avviso sulla luce (il 01/01/2027 compariva per sbaglio).
- [ ] «Zone scure»: un video con «No» e uno con «Tutto», su un quadro diverso dal maiale. Due colori scuri vicini restano diversi? Se va bene anche lì, si valuta di accenderla di base.
- [ ] Un quadro fotografato sul Pixel con luci diverse: il video non prende una tinta strana.

## 2. Rimaste dalla 1.7.0 (pubblicata il 28/12/2026)
Le prove fatte prima di pubblicare sono nella storia di questo file (tag `v1.7.0`).
- [x] (28/12/2026) Sul Pixel, aggiornamento dall'app: «Aggiornamenti» dice 1.7.0, quadri e foto ci sono ancora.
- [ ] «Novità» prima di installare: Mirko non ricorda di averla guardata. Si riprova al prossimo aggiornamento.
- [ ] Una seduta con pittura scura nuova nell'ultima foto: nel video resta scura.
- [ ] Sui prossimi quadri (da Mirko, 27/12/2026): foto di giorno e di sera dalla sua postazione, che è fissa in una stanza: colori simili e pittura nuova intatta. Un ambiente diverso è una prova in più, meno urgente.
- [ ] Una foto con la tela tagliata, tenuta con «Tienila così»: nessuno stacco di luce (sull'emulatore è a posto).

Rimaste dalle prime unità, sul Pixel (senza urgenza):
- [ ] «Nuovo quadro»: la tastiera si apre da sola? (se no: `LocalSoftwareKeyboardController.current?.show()`)
- [ ] Uscendo dalla fotocamera, il pallino verde in alto sparisce dopo qualche secondo.
- [ ] Permesso della fotocamera tolto dalle impostazioni: l'app spiega cosa fare. Poi ridarlo.
- [ ] Con la prossima versione: annullare la conferma di installazione (l'app lo dice e si può riprovare), poi vedere se si installa da sola ad app chiusa.

## 3. Sull'A25, dopo l'aggiornamento
- [ ] Aggiornamento con Blocco automatico acceso: che cosa dice l'app? I nomi dei menu Samsung nei testi («Sicurezza e privacy → Blocco automatico», «Consenti da questa origine») sono giusti?
- [ ] Snap: il contorno segue la mano senza ritardo, il telefono non scalda, il colpetto si sente. Se dà fastidio, si spegne con «Contorno».
- [ ] «Aggiornamenti» dice 1.7.0; quanti secondi impiega «Crea il video» con «Uniforma la luce» acceso.
- [ ] Quadri e foto ci sono ancora; scegliere con lei la cartella della copia di sicurezza.
- [ ] Quadro in corso con foto in orizzontale: «Foto» → «Ruota» finché è dritto.
- [ ] Carattere «A mano» della data: si legge bene? (sul Samsung può essere diverso)
- [ ] «Segna come finito»: prima compaiono i consigli sull'ultima foto; «Scatta un'altra foto» apre la fotocamera e il quadro resta in corso.
- [ ] Fotocamera: i consigli in alto si leggono, non coprono la tela inquadrata, e con «Consigli» spento non tornano.
- [ ] Foto mossa apposta: compare «La foto è mossa o sfocata». «Rifai la foto», scatta bene: in «Foto» ce n'è una sola, quella nuova.
- [ ] Foto con la lampada tutta da un lato: compare l'avviso sulla luce. Con la luce di tutti i giorni **non** deve comparire: se succede spesso, alzare la tolleranza (`MIN_BALANCE_SHARE`).
