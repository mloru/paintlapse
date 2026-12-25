# 21 — Girare foto e video (1.5.0)

Chiesto da Mirko il 25/12/2026: chi scatta con il telefono in orizzontale vedeva foto e video coricati, con la data sul lato sbagliato.

## Come funziona
- La schermata di scatto resta bloccata in verticale (serve all'overlay), quindi una foto fatta col telefono coricato **si salva coricata**. Non si tocca.
- `Painting.rotation` dice di quanti gradi girare il quadro **quando si mostra**: Foto, bordi della tela, scheda, cartolina, video. La data si scrive dopo aver girato.
- **Da sola:** alla prima foto del quadro l'app guarda come è tenuto il telefono (sensore, nessun permesso). Dalla seconda in poi non cambia più niente.
- **A mano:** «Ruota» in «Foto» e in «Video», un quarto di giro alla volta. Vale per tutto il quadro, anche per le foto già fatte.
- **Telefono girato a metà quadro:** la foto si allinea lo stesso alle altre, quindi nel video è dritta (`fotoConIlTelefonoGiratoSiAllinea`).

## Limiti
- Se le foto di un quadro sono fatte in parte in verticale e in parte in orizzontale, con «foto intera» alcune si vedono coricate, e in fotocamera la foto in trasparenza
  non combacia. Meglio tenere il telefono sempre nello stesso verso.
- Fotografando il quadro piatto sul tavolo il sensore non è affidabile: c'è «Ruota».
- Un quadro girato di lato ha fotogrammi più bassi di 1080 px: nel video si ingrandiscono.

## Da leggere, in ordine
1. `photo/Rotation.kt`. 2. `PaintingDao.rotate` e `setInitialRotation`. 3. `VideoMaker.read`. 4. `Quad.turned` in `align/Geometry.kt`: i bordi si trascinano sulla foto girata ma
si salvano nelle coordinate di quella vera.

## Dati
Database alla versione 4 (`rotation`, 0 per i quadri che c'erano già). Anche nel backup, con la copia di riferimento `1.5.0.zip`.
