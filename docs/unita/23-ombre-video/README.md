# 23 — Ombre fuori dal video

## Cosa e perché
Con «Uniforma la luce» acceso, dal video spariscono le ombre di passaggio (mano, pennello, lampada spostata). Niente AI: cambia solo la quantità di luce, punto
per punto. Foto e fotogrammi salvati non si toccano.

## L'idea in tre righe
**La pittura resta, l'ombra passa.** Un punto che nelle foto dopo è più chiaro, con lo stesso colore, era in ombra: si schiarisce di quel tanto. Uno che resta
uguale è pittura. Per questo servono tutte le foto insieme (idea di Mirko).

## Ordine di lettura
1. `ShadowRemover.clean` in `video/ShadowRemover.kt`: entra una lista di file, ne esce una uguale con al posto dei fotogrammi in ombra quelli corretti (in cache).
2. `ShadowFinder.find`: dove sono le ombre, in piccolo (270 punti di altezza). Tiene solo quelle estese almeno il 2% della tela.
3. `ShadowEdges.refine`: rimisura la luce dentro e sul bordo, solo con foto che lì non hanno ombra. Senza, restava il contorno.
4. `VideoMaker.make`: dove si innesta. La prima metà della barra di avanzamento è per le ombre.
5. `ShadowRemoverTest`: una tela disegnata dal test, di cui si conosce la versione senza ombra.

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

La seconda volta il risultato viene dalla cache (un giorno). Sul telefono non è misurato. Scarto dal prototipo: 0,3 livelli su 255.
Il test disegnato ha trovato due errori che le foto vere non mostravano: una zona in ombra dipinta poco dopo restava scura, e sul bordo un colore simile ingannava la misura.

## Limiti
Restano le ombre piccole, quelle nell'ultima foto e quelle presenti in tutte le foto (il cavalletto). Sotto le 3 foto non si fa niente. Un'ombra tolta male non
rovina nulla: si spegne l'interruttore. Valori scelti su due soli quadri: da confermare con uno nuovo.
