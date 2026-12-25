# 15 — Gestione di quadri e foto (per la prossima versione)

Eliminare una foto, rinominare un quadro, segnarlo finito (e tornare indietro), eliminarlo con tutte le sue foto.

## Dove si trova nell'app
- Foto: visore «Foto» → «Elimina», con conferma.
- Quadro: ⋮ sulla riga della lista → «Rinomina», «Segna come finito» / «Non è ancora finito», «Elimina» (con conferma e numero di foto).

## Scelte
- **Niente cestino:** l'eliminazione è definitiva, per questo c'è sempre la conferma.
- **Eliminare la prima foto** (il riferimento) è permesso: diventa riferimento la prima rimasta, si dimenticano i bordi e si riallinea tutto. La conferma
  lo dice, perché i bordi corretti a mano vanno ricontrollati.
- **Foto eliminata durante l'elaborazione:** il worker può finire dopo. `setAligned` e `setCanvas` controllano, dentro la transazione, che la foto esista
  ancora; altrimenti il risultato si butta.
- **Prima le righe, poi i file.** Se l'app muore a metà restano file inutili sul disco, mai una riga che punta a una foto sparita.
- **Finito** è solo un'etichetta: il quadro va in fondo alla lista e si può ancora fotografare.
- Schema del database invariato: nessuna migrazione.

## Da leggere, in ordine
1. `data/PaintingRepository.kt`: `deleteSession`, `deletePainting`.
2. `AppContainer.kt`: `deletePhoto`, `deletePainting`. Girano nello scope dell'applicazione: come un job in coda di Laravel, finiscono anche se lei
   cambia schermata.
3. `ui/paintings/PaintingListScreen.kt`: `PaintingMenu` e i dialog.

## Concetti, con paragoni PHP
- **`db.withTransaction { }`** è `DB::transaction()`: tutto o niente. I file non partecipano, quindi si cancellano dopo.
- **CASCADE** come in una migration Laravel: toglie le sessioni del quadro, ma non le foto sul disco.
- **`rememberSaveable { mutableStateOf<Long?>(null) }`** per il dialog: si ricorda l'id e non la posizione, così se la lista cambia non si elimina la voce sbagliata.
