# 25 — Colori simili nel video

## Cosa e perché
Una foto di mattina in mezzo a quelle di sera faceva cambiare di colpo i colori: le orecchie rosa diventavano rosso acceso e poi tornavano indietro. L'allineamento
pareggia già luminosità e tinta generale, ma non basta: sotto un'altra luce il rosa si accende e il beige no. Ora il video corregge **colore per colore**.
Vale solo con «Uniforma la luce» acceso; spento, si salta tutto. Foto e fotogrammi salvati non cambiano mai.

## La regola: la luce va e torna, la pittura resta
Contano solo i punti della tela **uguali prima e dopo** la foto da correggere. Se lì in mezzo il colore è diverso, era la luce: la pittura non torna indietro.
Una foto si corregge solo se:
1. almeno un quinto della tela è rimasto uguale prima e dopo;
2. i colori sono davvero lontani;
3. quello che si impara su metà della tela (a scacchi) funziona anche **sull'altra metà**.

## Ordine di lettura
1. `VideoMaker.make`: prima le ombre, poi i colori, poi il montaggio.
2. `ColorMatcher.correct` in `video/ColorMatcher.kt`: una foto alla volta, confrontata con le ultime che non è servito correggere e con le prossime.
3. `findShift`: le tre condizioni qui sopra.
4. `ColorShift.learn`: una matrice per tutti i colori, poi una tabella con quello che la matrice sbaglia.
5. `ColorCube`: il risultato già calcolato per 65×65×65 colori, da applicare ai milioni di punti della foto.
6. `FrameCache`: la cache dei fotogrammi ritoccati, tolta da `ShadowRemover` perché ora la usano in due.
7. Test: `ColorMatcherTest` (quadri disegnati), `EaselPhotosTest.iColoriDellaMattinaDiventanoComeQuelliDellaSera` (foto vere).

## Concetti, con paragoni PHP
- **Colori Lab:** un altro modo di scrivere un colore, in cui la distanza fra due colori somiglia a quella che vede l'occhio. 2 si nota appena, 10 è un altro colore.
- **`parallelStream()`:** fa più calcoli insieme e aspetta tutti i risultati, come `Http::pool()` di Laravel ma per i conti.
- **`by lazy`:** il valore si calcola la prima volta che serve e poi si tiene, come `once()` di Laravel.
- **`work: (target: (Int) -> File) -> List<Int>`:** un parametro che è una funzione, come un `callable`, ma con i tipi controllati dal compilatore.

## Misure
Distanza dai colori della sera, foto del 24/12 alle 08:18: orecchio da 18,7 a 1,0; muso da 9,0 a 1,1. Sull'emulatore 6 secondi per 12 foto, 14 per 80.
Sul Pixel (27/12/2026), 12 foto: circa 3 secondi; orecchio da 16-18 a 2, muso da 9-10 a 1. Prototipo su 42 quadri simulati con la stessa luce, anche
con molti ritocchi: **nessuno toccato**. Una prima versione, che guardava solo le foto prima, toglieva l'azzurro all'acqua appena dipinta: scartata.

## Limiti
- Una luce che cambia e **non torna più**, o la sola ultima foto, non si corregge: non si distingue dalla pittura nuova.
- Se due pitture sotto l'altra luce sembrano dello stesso colore, vince la più diffusa. Nelle foto del 24 mattina lingua e narici, magenta, vengono un po' marroncine.
