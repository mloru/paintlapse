# 27 — Video più vivo

## Cosa e perché
Dai primi video veri (quadro del maiale, 01/01/2027) sono usciti tre difetti, corretti qui. Foto e fotogrammi salvati non cambiano mai: si ritocca solo il video.
1. **Quadro finito spento.** L'allineamento porta tutte le foto alla luce della prima, che era la più scura. Ora si misura quanto l'**ultima** foto è cambiata e si applica a tutto
   il video la correzione inversa. Uguale per tutte, quindi niente sbalzi.
2. **Colore che torna indietro** (notato da Mirko). È il riflesso della lampada sulla pittura lucida, e c'è già negli originali. Dove una zona è uguale prima e dopo ma in mezzo
   è più chiara, si rimette quello che c'era.
3. **Striscia sotto la tela.** Si ritaglia l'1,2% da ogni lato, anche con «Uniforma la luce» spento. I primi due valgono solo con l'interruttore acceso.

## Ordine di lettura
1. `VideoMaker.make` e `encode`: ombre → colori → riflessi → luce finale e ritaglio (in `read`).
2. `video/FinalLight.kt`: la correzione unica. Luminosità intera, **tinta a metà**, poi si schiarisce finché i bianchi sono bianchi (al massimo 1,25 volte).
3. `LightNormalizer.gain` e `apply`: `normalize` divisa in due, per misurare su una foto e applicare alle altre.
4. `video/GlareRemover.kt`: i riflessi.
5. Test: `FinalLightTest` (foto vere), `GlareRemoverTest` (quadri disegnati).

## Concetti, con paragoni PHP
- **`gain`:** una griglia piccola di moltiplicatori, uno per zona e per colore. Ingrandita diventa una sfumatura morbida su tutta la foto.
- **Maschera:** un'immagine in bianco e nero che dice dove agire, come un `array_filter` sui punti dell'immagine. Con i bordi sfumati il ritocco non si vede.
- **`own(...)` e `withMats`:** le immagini di OpenCV stanno fuori dalla memoria gestita da Kotlin e vanno liberate a mano. `withMats` le libera alla fine, come un `finally`.

## Misure (8 foto del maiale, emulatore)
Cielo, lato scuro contro lato chiaro: da 0,79 a 1,03 (1 = uguali). Riflessi tolti in tutte e 6 le foto in mezzo, dall'1 al 6% della tela. Primo video in circa 10 secondi, il secondo in 2.

## Limiti e decisioni
- **Tinta a metà:** con tutta la tinta dell'ultima foto, fatta sotto una lampada calda, il cielo diventava grigio.
- **La prima e l'ultima foto tengono i loro riflessi:** senza un prima e un dopo, un velo e una mano di pittura più chiara sono indistinguibili. Si rimedia rifacendo la foto.
- Se la luce dell'ultima foto è molto sbilanciata, lo diventa tutto il video.
- L'ombra presente in tutte le foto **tranne l'ultima** si attenua da sola. Quella presente in tutte resta nel backlog.
