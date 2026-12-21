# Semantica e accessibilità in Compose

## L'albero semantico
Compose, accanto all'albero dei composable, costruisce un **albero semantico**: per ogni elemento «significativo» un nodo con
proprietà (testo, descrizione, ruolo, azioni come `onClick`, valore di uno slider). Lo leggono tre consumatori: **TalkBack**
(lettore di schermo), **uiautomator** (`scripts/ui.sh`, `tocca.sh`) e i **test Compose** (`onNodeWithText`, `onNodeWithContentDescription`).
Paragone PHP: gli attributi `aria-*`/`alt` dell'HTML, che servono sia agli screen reader sia ai test Dusk/Playwright.

## Modifier utili
- `Modifier.semantics { contentDescription = "…" }`: aggiunge proprietà al nodo (immagini senza testo, pulsanti-icona).
  `contentDescription = null` su un'`Image` decorativa (l'overlay) = «ignoralo».
- `stateDescription`: lo **stato** di un controllo («40%»); TalkBack lo legge dopo il nome. Lo slider dell'overlay ha nome
  «Opacità della foto precedente» e stato «40%».
- `clearAndSetSemantics { … }`: butta via i nodi figli e ne dichiara uno solo (l'icona «+» del FAB è decorativa).
- `Modifier.testTag("overlay")`: marcatore per i soli test, non per TalkBack.

## Merge degli alberi
Un `Button`/`FAB` **unisce** (merge) i nodi dei figli in uno solo cliccabile: il testo interno sparisce come nodo a sé. Nei test
si guarda l'albero unito (default) o quello non unito (`useUnmergedTree = true`). `printToLog("TAG")` stampa l'albero per capire.

## Il caso del FAB «Nuovo quadro»
Per uiautomator il nodo cliccabile del FAB aveva testo vuoto (`NAF=true`: *not accessibility friendly*): `tocca.sh` non lo trovava.
Correzione: `Modifier.semantics { contentDescription = "Nuovo quadro" }` sul FAB. Il test `PaintingListScreenTest` controlla
che la descrizione esista e che il nodo abbia l'azione di clic. TalkBack non legge il nome due volte perché, se un nodo ha una
`contentDescription`, usa quella e ignora il `text` interno (non perché l'icona sia nascosta).
