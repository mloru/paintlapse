# 19 — Scheda del quadro: piano

Anticipata allo snap (deciso con Mirko, 25/12/2026): chiede meno prove a mano.

- **Dove si apre:** ⋮ → «Scheda» su ogni quadro; toccando un quadro **finito**. Toccando un quadro in corso si apre ancora la fotocamera: è il gesto di ogni volta.
- **Contenuto:** prima e dopo con la linea da trascinare, date, sessioni, colori principali, pulsanti Foto / Video / Nuova foto, «Condividi la cartolina».
- **Colori:** dall'ultima foto raddrizzata, circa 12, k-means in Lab, sempre lo stesso risultato. Larghezza in proporzione all'area, con un minimo per i rari.
- **Tela non dipinta:** a quadro in corso non contano i punti rimasti bianchi **e** uguali alla prima foto. A quadro finito conta tutto, bianco compreso.
- **Cartolina:** JPEG in cache, condiviso con FileProvider. Niente galleria, niente rete.
- **Fuori:** ore, medie, record, confronti.

Test: colori e larghezze (JVM, scritti prima), cartolina e schermata (strumentati).
