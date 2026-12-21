# Backlog

Stati: `da fare` · `in corso` · `in revisione` · `fatto` · `bloccato` (motivo in "Serve Mirko").
Processo: [processo.md](processo.md). Riepilogo per Mirko: [prossimi-passi.md](prossimi-passi.md). Ogni unità ha la cartella `docs/unita/NN-nome/`.

## Versione 1.0 (Natale 2026)

| NN | Unità | Stato | Criterio di completamento |
|---|---|---|---|
| 00 | processo: documenti di lavoro | fatto | questo file e `processo.md` in `develop` |
| 01 | build: dipendenze aggiornate, backup cloud disattivato, firma di release | fatto | build debug e release firmata compilano; l'app parte sull'emulatore |
| 02 | lista dei quadri finta + navigazione (Navigation 3) | fatto | lista → schermata segnaposto con id → indietro; regge la rotazione |
| 02b | compileSdk 37.1 + Compose BOM 2026.12.00 (piattaforma installata da Mirko) | fatto | build, test e release OK; decisione dell'unità 01 aggiornata |
| 03 | permesso fotocamera + anteprima CameraX | fatto | anteprima sull'emulatore; permesso negato e negato per sempre gestiti; fotocamera rilasciata uscendo |
| 04 | aggiornamento: manifest, download, SHA-256, installazione con PackageInstaller | fatto | sull'emulatore, una build 2 servita da un server locale si installa sopra la build 1 |
| 05 | aggiornamento: controllo all'avvio e giornaliero (WorkManager), errori in italiano | fatto | worker pianificato con vincolo rete non a consumo; errori mostrati e non ritentati all'infinito |
| 06 | Room: Painting e Session | fatto | test sul DAO passano sull'emulatore |
| 07 | lista reale + "Nuovo quadro" | fatto | creare un quadro lo mostra nella lista e sopravvive al riavvio |
| 08 | scatto, ridimensionamento a ~2000 px, salvataggio in `filesDir` | fatto | sessione salvata con foto ridotta |
| 09 | blocco AE/AWB con Camera2Interop, ramo registrato | fatto | ramo usato salvato e visibile; fallback senza crash |
| 10 | overlay dell'ultimo scatto con opacità regolabile (default 40%) | fatto | overlay visibile e regolabile sull'emulatore |
| 11 | script di rilascio `rilascia.sh` (prepara APK, manifest e archivio locale; non pubblica) | fatto | con un URL https di prova produce APK firmato, manifest coerente e archivio con `mapping.txt`; rifiuta URL vuoto o http |

L'allineamento (feature 2) non è in 1.0: l'overlay usa l'ultimo scatto non allineato.

Idee future: esporta/importa archivio dei quadri.

## Serve Mirko
- **Completare il backup della chiave di firma** (oggi `.jks` e `keystore.properties` sono solo su Google Drive, insieme): (1) seconda copia di `~/keystores/paintlapse-release.jks` fuori da Drive (chiavetta o password manager); (2) password (`storePassword` in `keystore.properties`) e alias `paintlapse` nel password manager, poi togliere `keystore.properties` da Drive o metterlo in un archivio cifrato. Verifica di una copia: `sha256sum` = `ba23c723154aa40a22e3ac57a7f20337a4e95945b56af2119e3342c31545b5bb`.
- Scrivere il seriale del Pixel (`adb devices`) in `scripts/dispositivi-sviluppo.txt` (modello: `.esempio`); senza, gli script rifiutano di installare sul Pixel.
- Rivedere le unità fatte (vedi il README di ciascuna) e fare il merge di `develop` in `master`.
- Prove sul Pixel: unità 08 (vedi «Da provare sul Pixel» nel README: log `PaintLapseCamera`, 2000 px, 4 rotazioni; `scripts/foto.sh` funziona anche sul Pixel se il suo seriale è in `dispositivi-sviluppo.txt`), poi unità 03, 04 (aggiornamento via `adb reverse`: prima installazione con o senza conferma? stato su Samsung con Auto Blocker), 09 (con **uno scatto in release**: `installa.sh release`, `fonte STILL` nel log e riga in Aggiornamenti; tempo prima di «Scatta» all'apertura), 10; poi il criterio della feature 1 (20 scatti a mano libera).
- Prove sul Pixel/Samsung per l'unità 05: (a) dopo `adb install` la differita è rifiutata: l'app mostra «Aggiorna ora», il worker installa da solo a app chiusa; la prima installazione chiede conferma? (b) i nomi dei menu One UI nei testi («Sicurezza e privacy → Blocco automatico», «Consenti da questa origine») sono scritti a memoria: controllarli sul Samsung; (c) conferma annullata e `BLOCKED` con Auto Blocker non provati sull'emulatore.
- Decidere su Auto Blocker del Samsung: se lei lo riattiva, ogni aggiornamento automatico verrà bloccato (l'app lo segnala). Opzioni: lasciarlo disattivato, oppure accettare di disattivarlo a ogni aggiornamento. Verificare sul Samsung i nomi dei menu nei testi.
- Prova sul Pixel per l'unità 07: tastiera italiana, accenti e apostrofo nel titolo di un nuovo quadro, aspetto di lista e pulsante. Attenzione: i test strumentati (`NavigationTest`, `CameraPreviewTest`) svuotano il database dell'app di debug sul Pixel.
- **Telefono di lei: solo la build release firmata con la chiave vera, installata con `adb install -r`.** Mai debug né staging, mai «Run» da Android Studio, mai `adb uninstall` né «Cancella dati». Motivo: una build con firma diversa non può aggiornare quella installata, e Android Studio propone «disinstalla e riprova». La disinstallazione cancella tutti i dati di PaintLapse (database dei quadri e tutte le foto), senza possibilità di recupero: niente backup su cloud e niente foto in galleria, per scelta. Le altre app e i dati del telefono non vengono toccati.
- Pixel: verificare se la tastiera si apre da sola nel dialog «Nuovo quadro» (se no: `LocalSoftwareKeyboardController.current?.show()`).
- Da sapere per la feature 2 (emerso nel piano 09): il blocco AE/AWB vale dentro un singolo scatto, non tra sessioni diverse (giorni e luci diverse). Quindi non rende confrontabili le sessioni: probabilmente conviene normalizzare la luce sempre, non solo quando il blocco manca. Da decidere quando si progetta la feature 2.
- Prima del rilascio 1.0: creare il repository GitHub pubblico per i rilasci.
- **Backup dell'archivio dei rilasci:** includere `~/paintlapse-rilasci/` nei backup (insieme alla chiave). Contiene APK, manifest e `mapping.txt` di ogni versione data a lei: senza il `mapping.txt` giusto i crash della release non si leggono.
- **Giorno della prima installazione** (passi completi nel [README dell'unità 11](unita/11-script-rilascio/README.md)): (1) creare il repository GitHub pubblico dei rilasci; (2) impostare `updateManifestUrl` in `gradle.properties` (URL https definitivo del manifest, non cambia più) e committare; (3) `scripts/rilascia.sh --primo-rilascio 1 1.0 "Prima versione"` da `master`; (4) pubblicare con i comandi che lo script stampa e controllare con `scripts/controlla-pubblicazione.sh 1`; (5) sul Samsung: attivare Opzioni sviluppatore (7 tocchi su «Numero build») e Debug USB, autorizzare il PC, disattivare Auto Blocker solo per l'installazione, `adb devices` con **un solo** dispositivo, poi `adb install -r rilasci/1/paintlapse-1.0.apk`. **Regola: solo l'APK di `rilasci/<N>/`, mai Android Studio, mai `adb uninstall`.** Se compare `INSTALL_FAILED_UPDATE_INCOMPATIBLE`: fermarsi (disinstallare cancella tutti i dati). Al primo aggiornamento l'app chiede il permesso «Installa app sconosciute». Se riattivare Auto Blocker: vedi la decisione sopra (non scontato). A fine installazione disattivare il Debug USB.

## Note per le unità
- feature 2 e 4 (uso reale, da Mirko): lei scatta spesso con lampade puntate sulla tela o molto vicine. Attesi riflessi speculari sull'acrilico (zone bruciate che cambiano tra scatti), luce non uniforme centro/bordi, LED caldi. Impatti: allineamento (riflessi come falsi cambiamenti), normalizzazione Lab sul solo bordo (il bordo non rappresenta il centro), zone dimenticate (un riflesso bianco sembra tela vuota). Il set di test deve includere scatti con lampade vicine come le usa lei.
- 10: FAB «Nuovo quadro» sistemato (content-desc): `tocca.sh "Nuovo quadro"` ora funziona.
- 09 (fatto): `ExposureLocker.attach(camera)` dopo ogni bind (azzera opzioni e fuoco rimasti); il blocco si fa al tocco di «Scatta».
- 08/09: `CameraViewModel` ha già `CAMERA_RESOLUTION` (4:3) da riusare per `ImageCapture`; `unbind` va sempre eseguito sul main thread (vedi `bindToCamera`); un nuovo use case va passato anche a `bindToLifecycle` e a `unbind`.
- 05: il motore è `UpdateManager` (vedi README 04): mappare `UpdateError` in testi italiani, retry solo se `retryable` (solo `NETWORK`); `NeedsPermission` → «Apri impostazioni» (`ACTION_MANAGE_UNKNOWN_APP_SOURCES`); `NeedsUserAction` va lanciato da un'attività in primo piano (da un worker serve una notifica o rimandare); il successo arriva a un processo nuovo. Valutare `commitSessionAfterInstallConstraintsAreMet`. Il permesso `UPDATE_PACKAGES_WITHOUT_USER_ACTION` è già nel manifest.
- 05: `checkAndInstall()` con un giro già in corso restituisce lo stato transitorio (`Checking`/`Downloading`/`Installing`): trattarlo come «occupato». Se il giro viene cancellato durante `Installing`, lo stato resta `Installing` finché arriva l'esito (anche in ritardo): decidere se riportarlo a `Idle`.
- 04/05: `rilascia.sh` deve rifiutare `updateManifestUrl` vuoto o non https.
- 04/05: il rilascio deve conservare `mapping.txt` di ogni versione (fuori dal repo pubblico) e lanciare scripts/controlla-dex.sh.
- 05→rilascio: il worker gira al massimo ogni 24 h e solo con wifi: un aggiornamento può impiegare giorni ad arrivare; l'apertura dell'app controlla subito.
- 06: WorkManager 2.12.0 porta `room-runtime` 2.7.0: usare una versione di Room ≥ 2.7 e allinearla.
- Idea scartata nel 05 per tempo: mostrare in lista il `versionName` della versione pronta (il record non ce l'ha: andrebbe aggiunto a `UpdateRecord`).
- 09 (fatto, superata): `CameraViewModel.exposureLock` (`ExposureLock(ae, awb)`, in `photo/`) è passato a `ShotSaver` a ogni scatto: dopo il bind va aggiornato con il ramo usato (oggi sempre `false/false`). `cameraReady` diventa vero dopo il bind; ribloccare dopo ogni bind (la rotazione lo rifà).
- 10: la schermata di scatto è bloccata in verticale e `targetRotation` è sempre `ROTATION_0`: le foto hanno sempre lo stesso orientamento del sensore in verticale (JPEG senza EXIF, 3:4), quindi l'overlay combacia con l'anteprima senza conti. `Session.originalPath` è relativo a `filesDir`; `ShotFiles` costruisce i path. Nessuna foto allineata in 1.0: l'overlay usa `lastSession(paintingId).originalPath`.
- 11 (in revisione): `-PversionCode`/`-PversionName` valgono ora anche per la release; `rilascia.sh` rifiuta URL vuoto o http, conserva `mapping.txt` e `url.txt` (in `rilasci/<N>/` e nell'archivio privato) dopo `controlla-dex.sh`, controlla il versionCode contro archivio + tag + manifest online. `assembleRelease` con URL vuoto ora fallisce: per i controlli di sviluppo `-PconsentiUrlVuoto`.
- 08 (fatto): eccezioni di `create` e dello scatto gestite; `ResetAppDatabaseRule` cancella anche le foto.
