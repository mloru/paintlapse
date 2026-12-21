# CameraX: use case e lifecycle

CameraX nasconde Camera2 dietro due idee.

## Use case
Ogni funzione è un "use case" indipendente: `Preview` (anteprima), più avanti `ImageCapture` (scatto, unità 08).
Si **collegano** alla fotocamera insieme con `bindToLifecycle(owner, selettore, preview, ...)`. Il selettore
sceglie la camera (`DEFAULT_BACK_CAMERA`); se non esiste lancia `IllegalArgumentException`.
Paragone: i use case sono come i middleware che si montano sulla stessa richiesta.

## Il lifecycle comanda
Con `bindToLifecycle` CameraX segue il ciclo di vita del `LifecycleOwner`: apre la camera in `STARTED`, la chiude
quando va in background (HOME: dopo 2-3 s), la riapre al ritorno. Non serve gestire `onPause` a mano.
Il `LifecycleOwner` è quello della voce di Navigation 3, non l'Activity: al BACK scende a `CREATED` (CameraX chiude
già la camera) e poi a `DESTROYED`. L'`unbind(preview)` quando la coroutine di binding viene cancellata resta giusto
come pulizia esplicita (azzera anche `surfaceRequest`; vedi [coroutine-e-cancellazione](coroutine-e-cancellazione.md)).
Si toglie solo l'anteprima, non `unbindAll()`, per non spegnere use case di altre schermate.

## Anteprima in Compose
`Preview.setSurfaceProvider { request -> ... }` consegna un `SurfaceRequest`; il ViewModel lo mette nello stato e
`CameraXViewfinder(request, contentScale = Fit)` lo disegna. `Fit` mostra l'immagine **intera** (4:3, bande nere):
ciò che si vede è ciò che verrà scattato. `ResolutionSelector` con `RATIO_4_3_FALLBACK_AUTO_STRATEGY` fissa il formato.

## Verificare che la camera si liberi
`scripts/fotocamera.sh [libera|uso]` legge `dumpsys media.camera` e dice chi ha la camera aperta.
