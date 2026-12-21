# Composable, stato e state hoisting

Una funzione `@Composable` descrive l'interfaccia **a partire dai dati**: quando i dati cambiano,
Compose richiama la funzione e aggiorna solo ciò che serve (*recomposition*). Non si modificano
widget a mano: si cambiano i dati.

Paragone: un componente Blade/Livewire che riceve props e si ri-renderizza quando lo stato cambia.
Ma qui non c'è il server: tutto gira nel processo dell'app, in memoria.

## Stato
- `remember { mutableStateOf(x) }`: sopravvive alle recomposition, **non** alla rotazione.
- `rememberSaveable`: sopravvive anche a rotazione e morte del processo (salva in un `Bundle`).
  Come la sessione PHP rispetto a una variabile di richiesta.

## State hoisting
Una schermata "stateless" riceve i dati e le callback e non sa da dove vengono:
`PaintingListScreen(paintings, onPaintingClick)`. Chi la usa (la navigazione) decide cosa succede al
tap. Vantaggi: preview e test facili, nessuna dipendenza dalla navigazione.
Paragone: un componente Blade che emette un evento invece di fare lui la redirect.

Vedi `ui/paintings/PaintingListScreen.kt`.
