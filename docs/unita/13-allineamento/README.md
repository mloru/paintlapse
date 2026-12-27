# Unità 13 — allineamento (feature 2, versione 1.2.0)

## Cosa fa
Dopo ogni scatto l'app ricava un **fotogramma**: solo la tela, raddrizzata, alta 1080 px, sempre nella stessa posizione e con luce simile.
La foto originale non viene mai modificata, quindi si può sempre rifare tutto. Gli scatti fatti prima dell'aggiornamento vengono elaborati al
primo avvio. Il visore «Foto» mostra i fotogrammi; «Foto intera» fa vedere l'originale, «Bordi della tela» corregge gli angoli a mano.

## Risultato misurato (20 foto del 22/12/2026, elaborate dall'app sull'emulatore)
Spostamento tra fotogrammi consecutivi, in pixel a 1080 di altezza (criterio: < 2):

| | mediana | 95° percentile |
|---|---|---|
| scatti normali (1–17) | 0,07–0,32 | 0,19–0,85 |
| molto inclinato (18) | 0,50 | 1,44 |
| da lontano (19) | 0,57 | 1,60 |

La misura è indipendente dall'algoritmo: circa 170 riquadri della tela per coppia, cercati uno a uno nel fotogramma dopo. Il test richiede che
il 95° percentile stia sotto 2 px, non solo la mediana. 20 foto su 20 allineate; una foto senza tela viene rifiutata.
Video di prova «prima/dopo»: `testdata/video-prova/` (fuori da git).

## Come rivederla (in quest'ordine)
1. `align/AlignmentProcessor.kt`: il giro completo, dal database al file. Paragone PHP: il job di una coda Laravel; `AlignmentWorker` è il wrapper
   che lo mette in coda, `ExistingWorkPolicy.APPEND_OR_REPLACE` garantisce che ne giri uno alla volta.
2. `align/CanvasDetector.kt`: i quattro bordi della tela. Cerca linee dritte (trasformata di Hough) e sceglie il quadrilatero meglio appoggiato.
3. `align/ShotAligner.kt`: tre passi. **ORB** trova punti riconoscibili e li abbina; **RANSAC** scarta gli abbinamenti sbagliati e ricava
   l'omografia (la matrice 3×3 che descrive il cambio di punto di vista su una superficie piana); la **rifinitura a punti** arriva sotto il pixel.
4. `align/LightNormalizer.kt` + `LightFit.kt`: quanto è cambiata la luce, ignorando le zone dipinte nel frattempo.
5. `align/MatScope.kt`: le immagini di OpenCV stanno in memoria nativa, fuori dal garbage collector. Come `imagedestroy()` in GD, ma automatico.
6. `ui/canvas/`: angoli da trascinare con la lente. `ui/camera/CameraViewModel.kt` (`ShotCheck`): cosa succede dopo lo scatto.

## Decisioni prese in autonomia
- **Hough al posto di Otsu** per i bordi: Otsu fondeva tela, parete e foglio delle istruzioni; Hough ha preso 19 foto su 20 (nell'altra la tela è tagliata).
- **Confronto con il primo fotogramma e con l'ultimo**: il primo è la tela vuota, e a quadro quasi finito non le somiglia più.
- **Luce su tutta la tela, non solo sul bordo** come previsto: il bordo si dipinge. I punti dipinti si riconoscono e si scartano.
- **Tela tagliata** (regola decisa con Mirko il 24/12, dalla 1.3.0): se manca più dell'1% la foto resta **fuori dal video**, perché il pezzo mancante si potrebbe
  prendere solo da una foto più vecchia, cioè senza ciò che lei ha dipinto nel frattempo (le foto di prova, tutte uguali, lo nascondevano). L'app propone di rifarla;
  fino all'8% lei può scegliere «Tienila così», subito o più tardi da «Foto» («Usala lo stesso»). Oltre l'8% non si può tenere.
- **Schema del database invariato** nella 1.2.0; nella 1.3.0 due colonne in `session` (`visible_share`, `keep_cut`) con `AutoMigration` 1 → 2. In attesa = né file né score; non riuscito = solo lo score.
- **Tre tentativi al massimo** se il processo muore a metà: OpenCV è codice nativo e un suo crash chiude l'app.
- Se la prima foto non mostra la tela, diventa riferimento la prima in cui si riconosce, oppure si indicano gli angoli a mano.
- L'overlay in fotocamera resta la foto intera precedente: serve a ritrovare l'inquadratura, e il fotogramma ritagliato non aiuterebbe.
- Nell'APK di release solo `arm64-v8a` (Pixel e A25). OpenCV pesa circa 25 MB.

## Corretto dopo la prova sul Pixel (24/12)
- La **barra del cavalletto** finiva dentro la tela: ora, se tra due linee basse c'è una striscia di colore molto diverso dalla tela, vince quella più alta.
- **Riga scura** dove il pezzo mancante si unisce al fotogramma precedente: i pixel sul confine si scartano.
- Due test nuovi, che senza le correzioni falliscono. I quadri già iniziati conservano i vecchi bordi: si correggono con «Bordi della tela».

## Corretto il 27/12/2026: ombra netta e tela quasi bianca
Trovato con un quadro simulato: una foto con un'ombra netta veniva scartata. La posizione trovata da ORB era buona (circa 1,6 px di errore), ma la rifinitura la
**peggiorava**: ECC confronta l'immagine intera, e su una tela quasi bianca il segnale più forte sono il bordo dell'ombra e la pittura nuova, non i contorni sottili.
Con molta pittura nuova un fotogramma storto di oltre 4 px veniva perfino accettato.
Ora si seguono circa 3000 piccoli dettagli per fotogramma, avanti e indietro (`calcOpticalFlowPyrLK`), e decide la maggioranza.

| | Prima (ECC) | Ora (a punti) |
|---|---|---|
| 15 varianti simulate, errore vero | 0,06–20 px | 0,05–0,10 px |
| quadro simulato, foto allineate | 9 su 10 | 10 su 10 |
| 20 foto vere, coppia peggiore (95° percentile) | 1,61 px | 1,61 px |
| tempo a foto, emulatore | 1,4 s | 0,6 s |

- **Tolleranza di 6 px** nel voto finale: una tela vera non è piatta, e con 1–3 px le foto molto inclinate superavano i 2 px. Tra 5 e 8 il risultato è stabile.
- `alignmentScore` ora è la quota di punti ritrovati, non più la correlazione: i valori vecchi e nuovi non si confrontano. L'app non lo mostra.
- `ShotAlignerTest` disegna la tela da solo e conosce la posizione vera: gira anche senza le foto di `testdata/`.
- Le foto già allineate o già scartate restano come sono; per rifarle basta salvare di nuovo «Bordi della tela».

## Limiti
- Un'**ombra netta** (una lampada che proietta un pennello) resta visibile: si correggono solo le variazioni graduali. Consiglio per lei: luce diffusa.
- Se la prima foto ha luce molto gialla, tutto il quadro resta su quel tono.
- Il quadro che si riempie è stato provato **solo in simulazione** (tela vuota ricostruita dalle foto), non con un quadro vero dall'inizio alla fine.
- Nessuna foto di giorno, nessuna prova sull'A25.

## Rifare le prove
`scripts/prove-allineamento.sh` copia le foto sull'emulatore, poi i soliti test strumentati (senza le foto, quelli di allineamento si saltano).
