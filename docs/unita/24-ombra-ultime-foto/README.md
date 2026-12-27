# 24 — Ombra nelle ultime foto

## Cosa e perché
Fino alla 1.6.0 un'ombra si toglieva solo se in una foto **dopo** non c'era più. Se si dipinge sempre con la stessa lampada, le ultime foto hanno tutte la stessa
ombra e il finale del video resta scuro (visto da Mirko sul Pixel il 27/12/2026). Ora si guardano anche le foto **prima**.

## Il problema vero: ombra o pittura?
Tutte e due scuriscono. **Nel dubbio non si tocca**: meglio un'ombra di troppo che cancellare quello che lei ha dipinto. Una zona è ombra solo se:
1. è più scura di **tutte** le ultime 3 foto pulite in quel punto (in una sola poteva esserci un riflesso);
2. il suo bordo **non segue i contorni** del disegno (al massimo metà);
3. dentro **si legge ancora lo stesso disegno**, più scuro: la pittura lo coprirebbe;
4. si riconosce in ogni foto **fino all'ultima**, così nel video non sparisce per poi tornare.

## Ordine di lettura
1. `LastShadows.find` in `video/ShadowRemover.kt`: cerca foto per foto, poi torna indietro dall'ultima e tiene solo ciò che continua fino in fondo.
2. `LastShadows.search`: il confronto con le foto prima, e le regole 1-3.
3. `likeness`: la regola 3. È una correlazione: 1 = stesso disegno, 0 = niente in comune.
4. `lightAround`: la differenza di luce che c'è **anche fuori** dall'ombra si sottrae. Senza, restava una macchia della tinta dell'altra foto.
5. `ShadowEdges`, parametro `toTheEnd`: per queste foto i bordi si rimisurano solo con quelle prima.
6. Test: `EaselPhotosTest.lOmbraCheRestaFinoAllUltimaFotoSparisce` (foto vere), `ShadowRemoverTest.laPitturaScuraDellUltimaFotoNonSiTocca`.

## Concetti, con paragoni PHP
- **`object LastShadows`:** una classe con una sola istanza, come un servizio singleton nel container, ma senza container.
- **`private class Found(val area, val gain)`:** un DTO usato solo lì dentro.
- **`for (t in images.lastIndex downTo 1)`:** un ciclo all'indietro, senza `array_reverse`.
- **`bytes` invece dei logaritmi:** come tenere in memoria gli id e non i modelli: si calcola solo quello che serve, quando serve.

## Misure
| | Bordo sui contorni | Disegno uguale |
|---|---|---|
| Ombra vera, 4 foto del Pixel | 0,39-0,41 | 0,91-0,94 |
| Pittura nuova, stesso quadro | 0,75 | -0,16 |

Sulle foto vere la zona in ombra passa da -0,12 a circa +0,12, contro +0,18 della foto pulita (logaritmo della luce rispetto all'acqua accanto).
Video sul Pixel (27/12/2026): ombra sparita nelle 4 foto; il resto è identico alla 1.6.0.
Prototipo in Python su 28 quadri simulati di 12 foto: **nessuna pittura scambiata per ombra**. Con un'ombra finale aggiunta, però, l'ha riconosciuta in tutte le foto in 5 quadri su 28:
con molta pittura nuova o molto scura preferisce non toccare niente.

## Limiti
- Se non è sicura, l'ombra resta come prima: il rimedio è una foto in più senza ombra.
- Dove si è dipinto proprio in quella seduta, sul bordo dell'ombra può restare una lieve striscia più chiara o più scura.
- Un'ombra presente in tutte le foto non si vede, e una quasi nera non si recupera.
