# 23 — Ombre fuori dal video

## Cosa e perché
Con «Uniforma la luce» acceso, dal video spariscono le ombre di passaggio (mano, pennello, lampada spostata). Niente AI: cambia solo la quantità di luce, punto
per punto. Foto e fotogrammi salvati non si toccano.

## L'idea in tre righe
**La pittura resta, l'ombra passa.** Un punto che nelle foto dopo è più chiaro, con lo stesso colore, era in ombra: si schiarisce di quel tanto. Uno che resta
uguale è pittura. Per questo servono tutte le foto insieme (idea di Mirko).

## Ordine di lettura
1. `ShadowRemover.clean` in `video/ShadowRemover.kt`: entra una lista di file, ne esce una uguale con al posto dei fotogrammi in ombra quelli corretti (la cache è `FrameCache`).
2. `ShadowFinder.find`: dove sono le ombre, in piccolo (270 punti di altezza). Tiene solo quelle estese almeno il 2% della tela, o lo 0,4% se
   toccano il bordo (cavalletto). `acrossTheDrawing` scarta poi le zone che seguono i contorni dipinti.
3. `ShadowEdges.refine`: rimisura la luce dentro e sul bordo, solo con foto che lì non hanno ombra. Senza, restava il contorno.
4. `VideoMaker.make`: dove si innesta. La prima parte della barra di avanzamento (45%) è per le ombre, poi vengono i colori (unità 25).
5. `ShadowRemoverTest`: una tela disegnata dal test, di cui si conosce la versione senza ombra. `EaselPhotosTest`: le foto vere del Pixel.

## Concetti, con paragoni PHP
- **Logaritmo:** un'ombra moltiplica la luce (metà, un terzo). Nel logaritmo una moltiplicazione diventa una somma, e «quanta luce manca» è una sottrazione.
- **`FloatArray` e `Mat`:** `Mat` è l'immagine di OpenCV, in memoria nativa, veloce per i filtri ma da liberare a mano (`withMats`). `FloatArray` è un array di soli
  numeri, come `SplFixedArray` ma molto più compatto: serve per i conti punto per punto.
- **`Differences.forEachPoint`:** come un `cursor()` di Eloquent al posto di `get()`: legge una riga alla volta. Con tutto in memoria, a 40 foto l'app arrivava al limite.
- **`Executors.newFixedThreadPool`:** un gruppo fisso di worker, come `queue:work` con 2 o 3 processi, ma dentro l'app. Si esce solo quando sono tutti fermi.
- **`inline fun`:** il compilatore copia il corpo dove la chiami, così una lambda dentro un ciclo da 365.000 punti non costa niente.

## Misure (emulatore)
| | Tempo in più | Memoria dell'app |
|---|---|---|
| 10 foto, 3 con ombra | 2,5 s | 118 MB |
| 19 foto vere, 14 con ombra | 10 s | 129 MB |
| 40 foto, 30 con ombra | 24 s | 144 MB (limite 192) |

La seconda volta il risultato viene dalla cache (un giorno). Sul Pixel: 8 foto in 2,4-6 s, 12 in 8 s; sull'A25 non misurato. Scarto dal prototipo: 0,3 livelli su 255.
Il test disegnato ha trovato due errori che le foto vere non mostravano: una zona in ombra dipinta poco dopo restava scura, e sul bordo un colore simile ingannava la misura.

## Corretto dopo la prova sul Pixel (27/12/2026)
Stanza buia, due lampade puntate sulla tela e spostate ogni tanto: il caso peggiore. 8 foto in 2,4-6 secondi. Tre difetti trovati da Mirko nei video:
- **L'ombra del morsetto in cima restava.** Occupa l'1-1,6% della tela, sotto la soglia del 2%. Abbassata solo sul bordo. Restava poi una «V», perché il centro, quasi
  nero, era troppo diverso dal resto dell'ombra. Regola aggiunta: se la foto prima e quella dopo danno la stessa differenza, è luce. La pittura non torna indietro.
- **Pittura scura schiarita, e un bagliore bianco che nella foto non c'era.** In una foto dopo, la lampada si rifletteva sul viola lucido, e «dopo è più chiaro» sembrava
  «prima era in ombra». Un'ombra attraversa il disegno, un riflesso ne segue i contorni: il bordo delle ombre vere ci cade per il 20% al massimo, quello dei falsi
  dal 61% in su.
- **Stacco verticale in una foto tagliata.** Non è di questa unità: il pezzo mancante viene dalla foto precedente, che aveva un'altra luce. Ora prende quella lungo il
  confine (`LightNormalizer.matchAtSeam`). I fotogrammi già salvati restano com'erano.

La striscia scura in basso nelle ultime due foto è l'ombra dell'appoggio del cavalletto, con la lampada bassa davanti alla tela. **Resta anche aggiungendo dopo una
foto senza** (provato): è sottile e quasi nera, livello 7-30 su 255, e lì sotto non c'è più pittura leggibile da schiarire. Si evita alzando la lampada.

## Limiti
Restano le ombre piccole lontane dai bordi, quelle nelle ultime foto se non sono evidenti (`docs/unita/24-ombra-ultime-foto/`) e quelle presenti in tutte le foto (il cavalletto). Sotto le 3 foto non si fa niente. Un'ombra tolta male non
rovina nulla: si spegne l'interruttore. Valori scelti su pochi quadri: da confermare con uno nuovo.

