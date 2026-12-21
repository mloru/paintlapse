# Coroutine e cancellazione

Una coroutine è codice che può **sospendersi** (`suspend fun`) senza bloccare il thread: dove in PHP faresti
una chiamata sincrona che aspetta, qui il thread resta libero e il codice riprende dopo. Il thread principale
(main) non deve mai bloccarsi, altrimenti l'interfaccia si congela.

## Scope e cancellazione
Ogni coroutine vive in uno scope; quando lo scope finisce, la coroutine viene **cancellata**: la prossima
sospensione lancia una `CancellationException` che risale e interrompe tutto. In Compose
`LaunchedEffect(chiave) { ... }` lancia una coroutine quando entra nella composizione e la cancella quando ne
esce o cambia la chiave. È il modo per legare un lavoro "lungo" alla vita di una schermata.

## Il pattern `try { awaitCancellation() } finally { ... }`
In `CameraViewModel.bindToCamera` la funzione collega la fotocamera e poi **resta sospesa per sempre**
(`awaitCancellation()`); l'unico modo di uscire è la cancellazione, e il `finally` esegue la pulizia (`unbind`).
Paragone PHP: un `try/finally` attorno a una risorsa, con la differenza che l'"eccezione" è l'uscita dalla schermata.
Due regole:
- **mai catturare `CancellationException`** (né con `catch (e: Exception)`): inghiottirla rompe la cancellazione;
  per questo si cattura solo `IllegalArgumentException`;
- nel `finally` la coroutine è già cancellata: un'altra sospensione lì dentro verrebbe subito interrotta, quindi si usa
  `withContext(NonCancellable)`. Qui serve anche `Dispatchers.Main.immediate`: `unbind` di CameraX pretende il main
  thread (un test lo ha scoperto: la cancellazione può arrivare da un altro thread).

## `Mutex` e I/O (unità 04)
`UpdateManager.checkAndInstall` usa un `Mutex.tryLock()`: se un giro è già in corso restituisce lo stato corrente invece
di accodarsi (paragone: un lock file con `flock(LOCK_NB)`). La rete gira in `Dispatchers.IO` con `ensureActive()`:
vedi [io-bloccante-dispatchers-io.md](io-bloccante-dispatchers-io.md). In `checkAndInstall` `CancellationException` ha un
`catch` prima di quello generico, e viene rilanciata.
