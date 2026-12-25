# 19 — Scheda del quadro (per la prossima versione)

La storia di un quadro in una pagina: prima e dopo, date, sessioni, colori, foto, video e una cartolina da condividere.

## Dove si trova nell'app
- ⋮ sulla riga del quadro → «Scheda».
- Toccando un quadro **finito**. Toccando un quadro in corso si apre ancora la fotocamera: è il gesto di ogni sessione, aggiungere un passaggio lì sarebbe scomodo.

## Scelte
- **Colori:** al massimo 12, dall'ultima foto raddrizzata. Colori quasi uguali si uniscono, quelli sotto lo 0,4% si scartano: di solito sono sfumature ai confini.
- **Pastiglie in proporzione** all'area, con una larghezza minima. Le stesse larghezze nella schermata e sulla cartolina (`pillWidths`).
- **Tela non ancora dipinta:** a quadro in corso non conta un punto chiaro, quasi grigio **e** uguale alla prima foto. Limite: una zona dipinta di bianco
  entra nei colori solo quando il quadro è segnato come finito. Le soglie vanno controllate con le foto del quadro nuovo.
- **Stessa foto, stessi colori:** il k-means di solito parte da punti casuali, qui no.
- **Date e link (chiesti da Mirko):** «Modifica» cambia inizio, fine, data di acquisto e pagina del kit. Si salva tutto insieme. Niente date future, né una
  fine prima dell'inizio. All'inizio valgono il giorno in cui il quadro è stato creato nell'app e quello in cui è stato segnato finito.
- **Il link si apre nel browser:** l'app non scarica niente. Si accettano solo indirizzi `http` e `https`; da una frase incollata si prende il primo.
- **Database alla versione 3:** due colonne nuove, vuote per i quadri esistenti. Entrano anche nella copia di sicurezza; le copie vecchie si leggono ancora.
- **Lo spazio della foto c'è da subito:** prima i pulsanti saltavano in basso quando la foto finiva di caricarsi. L'ha scoperto la suite, con un tocco andato a vuoto.
- **Cartolina:** un JPEG in cache, condiviso solo se lei tocca il pulsante. Non finisce nella galleria.
- I colori sono quelli visti dalla foto, quindi risentono della luce: non sono i numeri dei barattolini.

## Da leggere, in ordine
1. `card/Palette.kt`: `extractPalette`, poi `pillWidths`. I casi sono in `PaletteTest`.
2. `card/PostcardMaker.kt`: il disegno della cartolina.
3. `ui/card/BeforeAfter.kt`: due foto sovrapposte, quella sopra ritagliata alla posizione della linea.
4. `ui/card/PaintingCardViewModel.kt` e `PaintingCardScreen.kt`.
5. `ui/card/DetailsDialog.kt` e `KitLink.kt`; `MigrationTest` per il database.

## Concetti, con paragoni PHP
- **`AutoMigration`** è una migration di Laravel scritta da Room, confrontando i due schemi salvati in `app/schemas/`.
- **k-means:** si scelgono 12 colori di partenza, ogni punto va al più vicino, ogni colore diventa la media dei suoi punti; si ripete.
- **Spazio Lab:** in RGB due colori «vicini» possono sembrare diversissimi; in Lab la distanza somiglia a quella che vede l'occhio.
- **`Canvas` di Android** è come le funzioni GD (`imagecreatetruecolor`, `imagefilledrectangle`, `imagettftext`).
- **`mapLatest`:** se arriva una foto nuova mentre si calcolano i colori, il calcolo vecchio si interrompe.
- **`semantics { setProgress }`:** chi usa TalkBack regola la linea come un cursore, senza trascinare.
