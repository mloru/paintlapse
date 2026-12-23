# ViewModel e StateFlow

Un `ViewModel` tiene lo stato della schermata **oltre la rotazione**: l'Activity viene ricreata, il ViewModel no.
Paragone: un componente Livewire con stato lato server, o un controller che (a differenza di Laravel) vive
tra una richiesta e l'altra finché la schermata esiste. Non sopravvive alla morte del processo: per quello c'è
lo stato salvato (`rememberSaveable`, back stack).

## Quanto vive
In Navigation 3 vive quanto la **voce del back stack** grazie a `rememberViewModelStoreNavEntryDecorator()`
(in `AppNavigation`): ruoti → è lo stesso; premi indietro → la voce sparisce e il ViewModel viene cancellato
(`onCleared`). Dalla UI si prende con `viewModel()`; senza argomenti serve un costruttore vuoto.

## StateFlow
Lo stato è un unico oggetto immutabile (`CameraUiState`, una `data class`: come un DTO) dentro un
`MutableStateFlow`, esposto in sola lettura come `StateFlow`. Per cambiarlo: `_uiState.update { it.copy(...) }`
(atomico, niente "leggi-modifica-scrivi" a mano). La UI lo osserva con `collectAsStateWithLifecycle()`, che
smette di ascoltare quando la schermata non è visibile. Regola: la UI **legge** lo stato e **chiama** funzioni
del ViewModel; non le modifica mai direttamente (flusso unidirezionale).

## Cosa NON mettere nel ViewModel
Riferimenti a `Activity`/`Context` di schermata (si perdono in rotazione: qui si passa `applicationContext` solo
per ottenere il `ProcessCameraProvider`) e tutto ciò che richiede l'Activity, come i permessi.

## ViewModel con dati dal database (unità 07)
`PaintingListViewModel` non tiene uno stato scritto a mano: lo **deriva** dal database.
```kotlin
val uiState = repository.observeOverviews()          // Flow di Room: riemette a ogni modifica
    .map { Loaded(it) }
    .stateIn(viewModelScope, WhileSubscribed(5_000), Loading)
```
Paragone: un controller che fa `Painting::withCount('sessions')->get()`, ma la «risposta» si aggiorna da sola.
- `stateIn` trasforma un `Flow` freddo in uno `StateFlow` con un valore iniziale. `WhileSubscribed(5_000)`: la query resta
  attiva finché la UI ascolta e per 5 s dopo (una rotazione dura meno: nessuna query rifatta); a UI sparita si ferma.
- **`Loading`**: la prima emissione del database arriva dopo qualche ms; senza uno stato «sto caricando» la UI mostrerebbe
  per un attimo «nessun quadro» (lampo dello stato vuoto).
- **Eventi di navigazione come stato**: dopo `create()` il ViewModel mette l'id in `openCamera: StateFlow<Long?>`; la UI naviga
  e chiama `onCameraOpened()` che lo riporta a `null`. Se fosse un callback, dopo una rotazione riferirebbe il back stack della
  composizione vecchia; se non lo si azzerasse, una rotazione riaprirebbe la camera. Si lancia in `viewModelScope`, non in
  `rememberCoroutineScope`: la creazione finisce anche se lo schermo ruota.
- Funzioni pure come `normalizeTitle` vivono fuori dalla classe e si provano con un normale test JVM.
