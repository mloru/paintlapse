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

## Lavoro che sopravvive alla schermata (unità 08)
`viewModelScope` muore quando la schermata esce (BACK): una foto a metà verrebbe persa. Per questo `ShotSaver` lancia il lavoro
nello **scope applicativo** (`appScope.async(Dispatchers.IO) { ... }`, in `AppContainer`) e il ViewModel fa solo `await()`.
Se il ViewModel viene distrutto, `await()` viene cancellato ma l'`async` **continua**: la foto si salva comunque e la lista,
che osserva il database, si aggiorna da sola. Paragone PHP: un job in coda (`dispatch()`) invece del codice dentro la richiesta
HTTP: chiudere il browser non lo ferma.
Nel ViewModel `catch (e: CancellationException) { throw e }` viene **prima** di `catch (e: Exception)`, altrimenti la
cancellazione verrebbe scambiata per un errore di salvataggio.
Limite: se la camera si chiude *durante* la cattura (non dopo), CameraX fallisce e la foto non esiste: lì non c'è nulla da salvare.

## Tempi massimi e `ListenableFuture` (unità 09)
- `withTimeoutOrNull(ms) { ... }` interrompe il blocco allo scadere e restituisce `null`: serve a «aspetta la conferma, ma non più
  di 1 s». Paragone PHP: `curl` con `CURLOPT_TIMEOUT`, ma per qualunque attesa. L'attesa cancellata annulla anche il lavoro dentro.
- CameraX restituisce `ListenableFuture` (Guava): `kotlinx-coroutines-guava` aggiunge `future.await()`. Ma i future di CameraX sono
  «non propaganti la cancellazione»: `await()` cancellato **smette di aspettare, non ferma** l'operazione della fotocamera.
  Un `await()` su un future che non si completa mai (camera staccata) va quindi avvolto in `withTimeoutOrNull`.
- Pulizia che deve avvenire sempre: `launch(NonCancellable) { ... }` o `withContext(NonCancellable)`, ma **con un suo tempo massimo**:
  non cancellabile vuol dire che un'attesa infinita blocca davvero. In `ShotSaver` lo sblocco parte appena finito lo scatto, in
  parallelo al salvataggio, e si attende alla fine.
- Un'operazione secondaria che non deve far perdere quella principale (`safely` in `ShotSaver`) cattura `Exception`, ma prima
  rilancia `CancellationException`.
