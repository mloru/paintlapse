# Permessi runtime e manifest

Dal manifest l'app **dichiara** ciò che vuole (`<uses-permission android:name="android.permission.CAMERA"/>`),
ma per i permessi "pericolosi" (fotocamera, posizione…) l'utente deve **concedere** a runtime, con un dialogo
di sistema. Paragone Laravel: il manifest è la `Gate::define` (cosa esiste), la concessione è la `Policy`
valutata a ogni richiesta, solo che l'ultima parola è dell'utente, non dell'app.

## Quattro stati, non due
Per la UI contano: **concesso**, **mai chiesto**, **negato** (Android lascia chiedere ancora) e **negato per sempre**
(dopo il secondo rifiuto, o "Non chiedere più", il sistema non mostra più il dialogo e `launch` torna subito "no").
Android non dice "negato per sempre" direttamente: si deduce da `shouldShowRequestPermissionRationale`, che è
`true` solo dopo un rifiuto ancora ripetibile. Ecco perché in `CameraPermission.kt` lo stato dipende anche dal
flag `asked` ("l'ho già chiesto in questa schermata").

## Come si chiede in Compose
`rememberLauncherForActivityResult(RequestPermission())` restituisce un launcher; `launcher.launch(CAMERA)` apre
il dialogo e il lambda riceve l'esito. Si chiede **una volta sola** all'apertura (`rememberSaveable`: la rotazione
ricrea l'Activity ma non ripete la richiesta); poi l'utente decide con i pulsanti. Tornando dalle impostazioni
di sistema `LifecycleResumeEffect` rilegge lo stato: così, concesso il permesso, l'anteprima parte senza riavvio.

## `uses-feature`
`<uses-feature android:name="android.hardware.camera" android:required="true"/>` dice allo store "serve una
fotocamera". Fuori dallo store (`adb install`) non filtra nulla: qui documenta soltanto il requisito.

## Provarlo
`scripts/permesso.sh reset` (come mai chiesto), `fisso` (negato per sempre), `grant`, `stato`. Attenzione: `revoke`
uccide il processo dell'app, quindi va riavviata. Un test strumentato che revoca il permesso uccide anche il test:
per questo i casi "negato" veri si provano a mano e il resto si testa sul composable stateless.
