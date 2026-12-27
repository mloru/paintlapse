# 23 — Ombre fuori dal video

**Stato (27/12/2026): prototipo sul PC riuscito, non ancora nell'app.** Completa «Uniforma la luce» (unità 22), senza AI e senza toccare le foto.

## Idea
**La pittura resta, l'ombra passa.** Si guardano tutte le foto insieme (idea di Mirko), a un quarto della misura:
1. un punto che in almeno due foto successive è più chiaro, con lo stesso colore, era in ombra: si schiarisce di quel tanto;
2. dove la foto prima e quelle dopo concordano l'ombra è certa, e la misura si estende alle zone vicine della stessa ombra (serve se vengono dipinte la volta dopo);
3. divieto: un punto che resta uguale anche dopo è pittura e non si tocca. Meglio un resto d'ombra che un colore falso.

4. si corregge solo un'ombra **estesa** (almeno il 2% della tela, dopo aver staccato i collegamenti sottili). Senza questa regola si schiarivano per sbaglio i riflessi scuri e un angolo del cielo. Nelle foto vere le ombre coprono il 5-6%, le correzioni sbagliate al massimo il 2,3%.

5. **bordi** (`prototipo_bordi.py`, a metà misura): dentro e attorno a ogni ombra trovata la luce si rimisura da capo, usando solo foto che in quel punto non hanno ombra. Prima si usavano anche foto con la stessa ombra appena spostata, e ne restava il contorno. Fa fede dove le foto prima e quelle dopo concordano; dove non concordano (pittura nuova) decide la zona vicina già certa.

## Misure (scarti su 255)
Contorno ancora visibile, lontano dalle linee del disegno (oggi → passi 1-4 → con il passo 5):
vere, foto 6: 9,8 → 2,1 → 1,1; foto 13: 10,1 → 2,4 → 1,5; foto 14: 4,0 → 2,2 → 1,6; simulate, foto 6: 7,8 → 5,4 → 1,0; foto 8: 8,0 → 1,9 → 1,4.
Simulata 3: misura non valida (l'immagine di confronto è spostata di poco), controllata a occhio.

La tabella qui sotto riguarda i soli passi 1-4:

| | Oggi | Prototipo |
|---|---|---|
| foto vere, zona dell'ombra del pennello | 42,7 | 2,7 |
| foto vere, zona dell'ombra colorata | 27,0 | 2,0 |
| simulato, foto 3, 6 e 8: parte d'ombra ancora visibile (oltre 12) | 100% | 6%, 13%, 7% |
| simulato, zone troppo chiare (oltre 12) | 0,83% | 0,85% |

Valori scelti guardando gli stessi due quadri su cui si misura: da confermare con un quadro mai usato.

## Limiti
- **Ombra sempre nello stesso punto in tutte le foto** (il cavalletto): non si distingue dalla pittura. Serve la prima foto a tela bianca (correzione «flat field»), non ancora provata.
- **Ultima foto:** non ha foto dopo, quindi non si corregge.
- **Ombre piccole** (sotto il 2% della tela): restano.
- Attorno all'ombra tolta la luce può differire di pochissimo dal resto: si vede solo amplificando.

## Passi
1. Provare il «flat field» sul quadro simulato con un'ombra fissa.
2. Portarlo in Kotlin/OpenCV (`video/`), sotto lo stesso interruttore, con cache; misurare tempo e memoria con 40 foto.
3. Test con ombra e pittura note, più le foto vere; prova sul Pixel.

`prototipo.py`, `prototipo_bordi.py` e `quadro_simulato.py` sono codice di prova (numpy, scipy, Pillow): `CARTELLA_DI_LAVORO` va sostituita e i fotogrammi vanno estratti dall'app.
