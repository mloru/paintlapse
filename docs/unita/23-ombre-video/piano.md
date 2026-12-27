# 23 — Ombre fuori dal video

**Stato (27/12/2026): prototipo sul PC riuscito, non ancora nell'app.** Completa «Uniforma la luce» (unità 22), senza AI e senza toccare le foto.

## Idea
**La pittura resta, l'ombra passa.** Si guardano tutte le foto insieme (idea di Mirko), a un quarto della misura:
1. un punto che in almeno due foto successive è più chiaro, con lo stesso colore, era in ombra: si schiarisce di quel tanto;
2. dove la foto prima e quelle dopo concordano l'ombra è certa, e la misura si estende alle zone vicine della stessa ombra (serve se vengono dipinte la volta dopo);
3. divieto: un punto che resta uguale anche dopo è pittura e non si tocca. Meglio un resto d'ombra che un colore falso.

## Misure (scarti su 255)
| | Oggi | Prototipo |
|---|---|---|
| 19 foto vere, variazione della luce, punti peggiori (p95) | 15,5 | 4,0 |
| simulato, zone rimaste troppo scure | 3,78% | 0,26% |
| simulato, zone troppo chiare (pittura cancellata) | 0,04% | 0,04% |

Parametri scelti: `TOL` 0,10, `VETO` 0,08, soglia 0,05, tinta 0,16. Provati sugli stessi due quadri: da confermare con un quadro vero.

## Limiti
- **Ombra sempre nello stesso punto in tutte le foto** (il cavalletto): non si distingue così. Serve la prima foto a tela bianca (correzione «flat field»), non ancora provata.
- **Ultima foto:** non ha foto dopo, quindi non si corregge.
- Restano un filo sul bordo dell'ombra e un bordino chiaro attorno ad alcune zone scure.

## Passi
1. Togliere il bordino chiaro; provare il «flat field» sul quadro simulato con un'ombra fissa.
2. Portarlo in Kotlin/OpenCV (`video/`), sotto lo stesso interruttore, con cache; misurare tempo e memoria con 40 foto.
3. Test con ombra e pittura note, più le foto vere; prova sul Pixel.

`prototipo.py` e `quadro_simulato.py` sono codice di prova (numpy, scipy, Pillow): `CARTELLA_DI_LAVORO` va sostituita e i fotogrammi vanno estratti dall'app.
