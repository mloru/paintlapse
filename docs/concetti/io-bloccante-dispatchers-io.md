# I/O bloccante e `Dispatchers.IO`

`HttpURLConnection` e le letture/scritture di file **bloccano il thread** finché i byte non arrivano. Le coroutine non
lo evitano da sole: `suspend` non significa "non bloccante". Se lo fai sul thread principale la UI si congela (e per la
rete Android lancia `NetworkOnMainThreadException`).

La regola: `withContext(Dispatchers.IO) { ...codice bloccante... }`. `IO` è un pool di thread pensato per attendere.
Paragone PHP: in PHP ogni richiesta ha il suo processo e bloccare è normale; qui c'è un solo thread "della UI", e il
codice bloccante va spostato altrove.

Conseguenze (vedi `update/Downloader.kt`):
- **Cancellazione cooperativa**: un `read()` bloccato non si interrompe da solo. Si chiama `ensureActive()` a ogni
  blocco letto e si usano timeout (connect 15 s, read 30 s) perché una rete morta non appenda tutto.
- **`finally { disconnect() }`** libera la connessione anche se si annulla o fallisce.
- Gli errori di I/O vanno **classificati** alla fonte (lettura = `NETWORK`, scrittura = `STORAGE`), perché il chiamante
  decide cosa fare (riprovare solo se è rete). Vedi [coroutine-e-cancellazione.md](coroutine-e-cancellazione.md).
