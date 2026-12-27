# 22 — «Uniforma la luce» nel video

## Cosa e perché
Dalla 1.2.0 ogni fotogramma ha la luce portata a quella delle foto precedenti, senza che si potesse scegliere. Ora in «Video» c'è l'interruttore
**«Uniforma la luce»**, acceso (deciso da Mirko, 27/12/2026). Spento, ogni foto ha la luce di quando è stata scattata. Vale solo per il video: foto, scheda e cartolina non cambiano.

## Come funziona
Il fotogramma salvato è lo scatto moltiplicato per una sfumatura morbida (`LightNormalizer`). `TrueLight` ricava quella sfumatura confrontando fotogramma e
foto originale, e la toglie. Quindi:
- vale anche per i quadri già iniziati e per le copie recuperate; niente database da cambiare, niente fotogrammi doppi;
- la posizione è quella del fotogramma, quindi la tela non trema;
- il risultato sta in cache per un giorno: cambiando transizione non si rifà il calcolo.

Se l'originale manca o non si riconosce, si usa il fotogramma con la luce uniformata e resta una riga nel log (`TrueLight`).

## Come rivederla
1. `video/TrueLight.kt`; 2. `matchFrame` in `align/ShotAligner.kt`; 3. `VideoMaker.make(evenLight)`; 4. `changeLight` e `showSample` in `VideoViewModel`; 5. `SwitchRow` in `VideoScreen`.

## Misure (emulatore, foto vere, scarto medio su 255 rispetto allo scatto)
| Foto | Luce uniformata | Luce vera ricavata |
|---|---|---|
| 3, 11, 12 (luci simili alla prima) | 4,4 – 7,4 | 1,0 – 1,3 |
| 14, 15, 18 (lampade diverse) | 25,5 – 37,6 | 1,1 – 1,4 |

Circa 0,17 s in più a foto; sull'A25 non misurato. Confronto da guardare: `verifiche/luce/confronto.jpg` (solo sul PC).
Limite: un punto diventato bianco pieno per la correzione non torna esattamente com'era.

## Decisioni prese in autonomia
- **Non si ricorda:** riaprendo «Video» è di nuovo acceso, così si spegne sempre di proposito. L'alternativa era ricordarlo come la data.
- Interruttore e non casella, uguale a «Data sulle foto».

## Il video aspetta le foto in lavorazione
Trovato da Mirko il 27/12/2026: creando il video mentre l'app allineava ancora, le foto mancanti restavano fuori senza avviso. Ora il pulsante resta spento
e si riaccende da solo (`waiting` in `VideoUiState`). Si aspetta solo se il lavoro in background è davvero in coda o in corso (`alignmentRunning`): una foto
rimasta indietro per un guasto non blocca il video. Paragone Laravel: si guarda se il job è in coda, non solo se la riga è «da fare».

## La prima foto a tela bianca
Consigliata sotto l'interruttore e in «Nuovo quadro», con il motivo (chiesto da Mirko, 27/12/2026). Oggi non è indispensabile: conta che la prima foto abbia una
buona luce, perché le altre prendono la sua. Il bianco servirà per ricavare i colori veri (backlog, «Luce uniforme nel video»), e dopo non si può più fotografare.

## Provato sul Pixel (27/12/2026)
Quadro con luci diverse, video acceso e spento. Spento, i colori sono quelli delle foto originali (differenza tipica circa 1, su foto raddrizzate a mano); acceso, le foto si somigliano.

## Dopo
Le ombre di passaggio si tolgono nell'unità 23, quelle rimaste fino all'ultima foto nella 24, e i colori fra giorno e sera si pareggiano nella 25. L'ombra presente in tutte le foto resta: vedi «Luce uniforme nel video» nel backlog.
