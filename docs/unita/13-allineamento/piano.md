# Unità 13 — allineamento (feature 2, versione 1.2.0)

Obiettivo: ogni scatto diventa un fotogramma con la sola tela, raddrizzata, sempre nello stesso posto e con luce simile.
Criterio: spostamento residuo tra fotogrammi consecutivi < 2 px a 1080 px di altezza, sulle 20 foto del 22/12/2026.

1. `align/CanvasDetector`: quattro bordi della tela con le linee di Hough. Otsu (previsto in CLAUDE.md) provato e scartato: fonde tela, parete e foglio.
2. `align/ShotAligner`: ORB + ratio test contro il riferimento **e** contro l'ultimo fotogramma allineato (il riferimento è la tela vuota: a quadro
   avanzato quasi nulla corrisponde più), RANSAC, rifinitura ECC con maschera. Rifiuta: poche corrispondenze, tela tagliata, geometria assurda, ECC basso.
3. `align/LightNormalizer`: guadagno per canale liscio (polinomio di 2° grado) stimato in modo robusto sui punti non cambiati. Non solo il bordo:
   il bordo di questi quadri si dipinge.
4. `align/AlignmentProcessor` + `AlignmentWorker`: elabora gli scatti in attesa, anche quelli fatti prima dell'aggiornamento. L'originale non si tocca mai.
5. UI: esito dopo lo scatto («rifai»), foto raddrizzate nel visore, correzione manuale dei bordi.
6. Schema Room invariato: in attesa = path e score nulli; non riuscito = path nullo e score presente.
7. Prove: strumentate con le foto vere, simulazione del quadro che si riempie, release sotto R8.
