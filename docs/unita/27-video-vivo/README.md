# 27 — Video più vivo

## Cosa e perché
Dai primi video veri (quadro del maiale, 01/01/2027) sono usciti tre difetti, corretti qui. Foto e fotogrammi salvati non cambiano mai: si ritocca solo il video.
1. **Quadro finito spento.** L'allineamento porta tutte le foto alla luce della prima, che era la più scura. Ora si misura quanto l'**ultima** foto è cambiata e si applica a tutto
   il video la correzione inversa. Uguale per tutte, quindi niente sbalzi.
2. **Colore che torna indietro** (notato da Mirko). È il riflesso della lampada sulla pittura lucida, e c'è già negli originali. Una zona dipinta non sbiadisce: se in una foto vicina
   (fino a 8 prima e 8 dopo) la stessa pittura è più scura e piena, si prende da lì. Vale anche per la prima e l'ultima foto.
3. **Striscia sotto la tela.** Si ritaglia l'1,2% da ogni lato, anche con «Uniforma la luce» spento. I primi due valgono solo con l'interruttore acceso.

## Ordine di lettura
1. `VideoMaker.make` e `encode`: ombre → colori → riflessi → luce finale e ritaglio (in `read`).
2. `video/FinalLight.kt`: la correzione unica. Luminosità intera, **tinta a metà**, poi si schiarisce finché i bianchi sono bianchi (al massimo 1,25 volte).
3. `LightNormalizer.gain` e `apply`: `normalize` divisa in due, per misurare su una foto e applicare alle altre.
4. `video/GlareRemover.kt`: i riflessi. `compare` decide se è «la stessa pittura più un po' di bianco», `clean` sceglie la foto da cui copiare,
   `calmGrain` spegne i granelli di luce sulla trama della tela, solo nella pittura scura.
5. Test: `FinalLightTest` (foto vere), `GlareRemoverTest` (quadri disegnati).

## Concetti, con paragoni PHP
- **`gain`:** una griglia piccola di moltiplicatori, uno per zona e per colore. Ingrandita diventa una sfumatura morbida su tutta la foto.
- **Maschera:** un'immagine in bianco e nero che dice dove agire, come un `array_filter` sui punti dell'immagine. Con i bordi sfumati il ritocco non si vede.
- **`own(...)` e `withMats`:** le immagini di OpenCV stanno fuori dalla memoria gestita da Kotlin e vanno liberate a mano. `withMats` le libera alla fine, come un `finally`.

## Misure (8 foto del maiale, emulatore)
Cielo, lato scuro contro lato chiaro: da 0,79 a 1,03 (1 = uguali). Riflessi tolti in tutte e 8 le foto, dall'8 al 40% circa della tela (la prima versione, più prudente, si fermava al 6% e se ne vedevano ancora molti). Fascia scura sotto il muso: luminosità 65-67 in 7 foto su 8 e 75 nella quinta (prima 67-84). Primo video in circa 15 secondi, il secondo in 2.

**Controprova con le foto originali** (chiesta da Mirko, 01/01/2027; script fuori dall'app, in `verifiche/primo-quadro/`): originali raddrizzati da capo e confrontati col video. Con la soglia normale: pittura comparsa
prima del tempo 0%, colori assenti da tutte le foto 0%, pittura sparita 0% (nella foto 4 segna 0,6%, ma sono nuvole che nell'originale erano in ombra). Errori messi apposta: trovati tutti e tre.
Le zone cambiate, fra 0,2 e 5% della tela, sono ombre e riflessi. Dove le foto non concordano vale la più scura, non la media: la media contiene i riflessi.

## Limiti ricavati dalle foto (01/01/2027, ramo `feature/video-stabile`)
Mirko ha notato che la fascia marrone cambiava fra un fotogramma e l'altro, e ha chiesto se le correzioni rischiassero di rovinare altri quadri. Sì: alcune soglie valevano solo per il maiale.
- **Stessa pittura, stessa foto.** Per ogni punto si prende la prima foto fra le più scure, la stessa per tutto il video (`pickSource`). Prima la scelta cambiava a ogni fotogramma, e con lei la trama.
- **Quanto può cambiare un colore** si misura per ogni coppia di foto (`usualOff`): scarto tipico più 4,5 volte la sua variazione. Fra la foto 5 e la 1, con luci diverse, è 11,4; con luci simili circa 6. Prima era 8 per tutte.
- **Che cos'è «bianco»** si misura sulla prima foto (`neutral`). Sotto una lampada calda la tela è beige: scambiata per pittura, veniva riempita con i colori dipinti dopo. Il difetto era anche nella versione precedente.
- **Zona ridipinta** (`sameCoat`): se il colore cambia una volta e resta fermo (almeno 2 foto prima e 3 dopo) è pittura, e non si tocca. Prima tornava al colore vecchio.

Pittura che non cambia, variazione media fra una foto e la successiva (livelli su 255): maiale da 3,9 a 3,1 rispetto alla versione precedente. Serie del Pixel mai usate per tarare, prima e dopo il passaggio dei riflessi:
2,6 → 1,8, 4,6 → 2,0, 4,4 → 2,9. Colori assenti da tutte le foto: al massimo 0,2% della tela. Togliere la tinta prima del confronto non serve: quella rimasta è sotto l'1%.
**Attenzione:** sono altre luci e un altro telefono, ma quasi sempre lo stesso soggetto. Il primo quadro davvero diverso sarà «Lucilla». Una zona ridipinta nelle ultime due foto può ancora tornare al colore vecchio.
Con 19 foto il passaggio dei riflessi richiede circa 50 secondi sull'emulatore (16 con 9 foto): da misurare sul telefono.

## Limiti e decisioni
- **Tinta a metà:** con tutta la tinta dell'ultima foto, fatta sotto una lampada calda, il cielo diventava grigio.
- **Un riflesso resta** se la stessa pittura non si vede senza riflesso in nessuna delle foto vicine, o se è su una zona quasi bianca.
- **Una zona ridipinta con lo stesso colore più chiaro** verrebbe presa per un riflesso: in un paint by numbers ogni zona ha un colore solo, quindi si accetta.
- **Filetti di tela non ancora dipinti** (attorno alla bocca del maiale): sembrano riflessi e si riempivano a metà con la pittura futura. Da una foto successiva non si copia accanto alla tela
  bianca né sulle righe chiare e strette; da una precedente sì, perché se lì c'era già pittura, tela non è. Prova: `ilFilettoNonDipintoResta`.
- **Numeri e contorni già coperti** non devono ricomparire: dove l'altra foto ha un segno stampato che qui non c'è più, non si copia.
- Se la luce dell'ultima foto è molto sbilanciata, lo diventa tutto il video.
- L'ombra presente in tutte le foto **tranne l'ultima** si attenua da sola. Quella presente in tutte resta nel backlog.
