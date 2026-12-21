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
