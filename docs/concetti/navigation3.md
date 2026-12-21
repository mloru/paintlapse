# Navigation 3

Libreria di navigazione per Compose. Il **back stack è una lista di chiavi** che possiedi tu:
- una chiave è una `data class`/`data object` serializzabile che implementa `NavKey`
  (`PaintingList`, `Camera(paintingId)`);
- `rememberNavBackStack(PaintingList)` crea la lista e la salva (rotazione, morte del processo);
- `NavDisplay` mostra la chiave in cima; `entryProvider { entry<Camera> { key -> ... } }` dice
  quale schermata corrisponde a quale chiave.
- Navigare = `backStack.add(Camera(2))`; tornare = `removeLastOrNull()`.

Paragone: il router di Laravel, ma al posto di URL e `route('quadro', $id)` ci sono oggetti tipizzati;
i parametri sono campi della chiave, niente stringhe. Lo "stack" è la cronologia del browser.

Le schermate non conoscono la navigazione: ricevono callback (state hoisting). Solo
`navigation/AppNavigation.kt` sa che `onPaintingClick` fa `backStack.add(...)`.

Le chiavi si salvano con kotlinx.serialization: vedi [kotlinx-serialization.md](kotlinx-serialization.md).
I serializer sono generati a compile time (niente reflection) e le regole keep arrivano con le
librerie; verificato in release. Vedi [build-debug-release-r8.md](build-debug-release-r8.md).
