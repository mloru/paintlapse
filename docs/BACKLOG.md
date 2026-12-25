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
| 12 | vedere le foto precedenti di un quadro (1.1.0, versionCode 2) | fatto | dalla lista si apre l'ultima foto e si scorrono le altre con la data |
| 13 | allineamento degli scatti (feature 2, per la 1.2.0) | fatto e pubblicato (1.2.0), manca la prova sul Pixel | sulle 20 foto, residuo tra fotogrammi consecutivi < 2 px: misurato al massimo 1,60 px (95° percentile) |
| 14 | video timelapse (feature 3, per la 1.3.0) | fatto sull'emulatore, manca la prova sul Pixel | si riproduce nella galleria Samsung e su WhatsApp: da provare |

L'allineamento (feature 2) non è in 1.0: l'overlay usa l'ultimo scatto non allineato.

**Consegnata il 24/12/2026.** È arrivato un quadro nuovo: prima prova vera con una tela che parte bianca.

## Prossimi aggiornamenti
- **La disinstallazione non deve far perdere quadri e foto (chiesto da Mirko, 24/12/2026).** Scritta nel ramo `feature/copia-dati`, per la 1.4.0: copia in una
  cartella scelta da lei con ripristino (scheda: `docs/unita/16-copia-dati/`) e `hasFragileUserData`. Provato davvero da Mirko su un emulatore (25/12/2026): recuperato tutto.
  Poi, su sua richiesta, uno zip per quadro al posto dei file sciolti: anche il recupero dagli zip è provato da Mirko, 12 foto su 12 identiche.
  Finché la 1.4.0 non è sul telefono di lei, con una cartella scelta, lì resta vietato disinstallare.
- **Eliminare una foto, rinominare, segnare finito ed eliminare un quadro (chiesto da Mirko, 25/12/2026):** scritto, per la 1.4.0. Scheda: `docs/unita/15-gestione-quadri/`.
- **Recuperare la copia un quadro alla volta (ok di Mirko, 25/12/2026). Bassa priorità, dopo la 1.4.0.** Oggi `BackupManager.restore` estrae tutte le foto in una cartella di
  appoggio e poi le copia: per un po' serve il doppio dello spazio. Stima con 25 quadri da 90 foto: copia di 1,6-1,8 GB, circa 3,5 GB liberi per recuperarla.
  Da decidere: se si interrompe a metà, i quadri già recuperati restano; riprovando non devono diventare doppioni.
- **Copia automatica su Google Drive (chiesto da Mirko, 25/12/2026).** Opzione in più nella schermata «Backup/ripristino», spenta di default, accanto alla
  cartella sul telefono: copre anche il telefono perso o rotto. **Cambia un vincolo di `CLAUDE.md`** («Tutto in locale», «l'unica chiamata esterna è l'LLM»):
  il vincolo si aggiorna quando si realizza. L'attivazione è una scelta esplicita di lei, che vede cosa parte (foto originali con la stanza intorno).
  Da verificare nella documentazione prima di progettare: accesso con l'account Google e permesso limitato ai soli file creati dall'app; se serve un progetto
  Google Cloud di Mirko e se l'accesso scade; se il selettore di cartelle di Android accetta Drive (probabilmente no). Solo con rete non a consumo.
  Si riusano formato e regole della copia locale (`backup/`, interfaccia `BackupFolder`).
- **Data delle foto nel video: fatta** (25/12/2026, `docs/unita/17-data-video/`), per la 1.4.0. **Alla release ricordare a Mirko di controllare il carattere «A mano» sull'A25.**
- **Versioni (deciso da Mirko, 25/12/2026):** dopo la 1.3.1 una versione sola, la 1.4.0. Anche per le prossime: il lavoro resta «In preparazione» nel changelog e prende il numero quando Mirko dice di
  pubblicare. In quel momento Claude gli ricorda le prove: `docs/prove-prossima-versione.md`. Sostituisce la divisione in 1.4.0 e 1.5.0.
- **«Controlla ora» riscarica l'aggiornamento già pronto** (visto da Mirko, 25/12/2026; confermato leggendo il codice): con l'installazione programmata
  l'unico pulsante è «Controlla ora», e ogni giro di `UpdateManager.checkAndInstall` svuota la cartella e riscarica. Anche «Aggiorna ora» riscarica prima di installare.
  Fix: se c'è un APK già scaricato della versione del manifest, con SHA-256 giusto, usarlo; nello stato «programmata» mostrare «Installa ora» come pulsante principale.
- **«Rete assente o lenta» anche quando la rete va** (visto da Mirko, 25/12/2026, con la release 1.5.0 pubblicata senza file): `Downloader` tratta ogni risposta HTTP
  non 2xx come `NETWORK`. Fix: errore distinto, sempre riprovabile, con un testo tipo «L'aggiornamento non è ancora disponibile, riproverò più tardi».
- **Novità nell'app: fatto** (`docs/unita/20-novita/`; chiesto da Mirko, 25/12/2026; sostituisce «changelog non visibile dall'app»):** dopo ogni aggiornamento l'app mostra cosa c'è di nuovo,
  in parole semplici; una pagina «Novità» elenca tutte le versioni con numero e data. Fonte unica `CHANGELOG.md`, da aggiornare a ogni versione. Nella 1.4.0.
- **Nuova icona: fatta** (25/12/2026, scelta da Mirko: «La tela intera», `docs/icona/`). Nel ramo della 1.4.0. Da vedere sul Pixel, anche con le icone a tema.
- **Luce uniforme nel video (idea di Mirko, 25/12/2026).** Il cavalletto fa ombra in alto al centro del quadro. Interruttore nella schermata «Video»: toglie
  l'ombra e uniforma la luce **solo nel video**, le foto salvate restano come sono. Come la data: spento all'inizio, ricordato, con anteprima su una foto vera, indipendente dagli altri. Niente AI, solo calcolo ripetibile. Idea tecnica (correzione «flat field»): la prima
  foto è la tela bianca, quindi le sue differenze di luminosità sono luce e ombra, non pittura; tolti linee e numeri se ne ricava una mappa e si divide.
  Le foto dopo sono già portate alla luce della prima (`docs/unita/13-allineamento/README.md`), quindi la stessa mappa vale per tutte. Da provare prima sul PC, con le foto
  del quadro nuovo. Rischi: ombra netta che si sposta tra una foto e l'altra (aloni), disturbo nelle parti molto scure, prima foto non bianca (la mappa non vale).
- **Zone dimenticate, aggiunte approvate da Mirko (25/12/2026):** tocco su «È già dipinta» per togliere una segnalazione, che non torna più; testo prudente
  («Controlla questi punti»); solo su richiesta di lei, senza avvisi.
- **Prima foto a tela bianca: fatto** nella 1.4.0 (25/12/2026): promemoria quando si dà il nome al quadro e nella fotocamera. Per la luce uniforme quella foto va fatta sul cavalletto, con la luce di sempre.
- **Da osservare con il quadro nuovo:** bordi riconosciuti su una tela bianca; allineamento mentre la tela cambia davvero (le prove finora erano su un quadro
  quasi fermo); durata del controllo sull'A25; aggiornamenti con Blocco automatico.
- **Ordine deciso con Mirko (25/12/2026):** data nei video → scheda del quadro (anticipata: meno prove a mano) → novità nell'app → snap a calamita. Poi zone dimenticate (servono le foto del quadro
  nuovo dalla tela bianca), Google Drive, suggerimenti.
- **Scheda del quadro: fatta** (25/12/2026, `docs/unita/19-scheda-quadro/`), per la 1.4.0. Con il quadro nuovo controllare che la tela non dipinta resti fuori dai colori. Idea approvata: Toccando un quadro: date di inizio e fine, numero di sessioni, video, colori principali;
  «prima e dopo» con un cursore da trascinare; cartolina da condividere (quadro, titolo, date, colori). Colori: circa 12, calcolati sul telefono
  dall'ultima foto raddrizzata, in una fila di pastiglie **larghe in proporzione a quanto quel colore occupa nel quadro** (idea di Mirko), con una
  larghezza minima per i colori rari. Attenzione: a quadro in corso il bianco della tela non dipinta conterebbe come colore. Niente ore, medie o record.

**Scatto guidato («snap», idea di Mirko, 23/12/2026):** durante l'inquadratura l'app riconosce la tela, ne mostra il contorno e segnala quando coincide con lo scatto precedente (eventualmente scatta da sola). Da valutare dopo la feature 2, di cui riusa il codice; niente punteggi, solo un aiuto visivo.
Precisazione di Mirko: deve «offrire resistenza» vicino alla posizione giusta, senza impedire il movimento, come una calamita. Deciso: **dopo il video**. Proposta: contorno che si aggancia (soglia di uscita più larga di quella di entrata) + un colpetto di vibrazione; eventuale secondo passo, anteprima che resta agganciata entro un piccolo margine. L'allineamento resta sempre attivo; con lo snap l'overlay diventerebbe facoltativo, da decidere provando.

## Ripresa (25/12/2026)
- **1.5.0 (versionCode 8), 25/12/2026:** girare foto e video (`docs/unita/21-rotazione/`). Pubblicata in fretta su richiesta di Mirko: provata su emulatore, non a mano sul Pixel.
- **1.4.0 (versionCode 7) pubblicata il 25/12/2026** e controllata online; provata da Mirko sul Pixel. Suite 130 su 130. Prove rimaste sull'A25: `docs/prove-prossima-versione.md`, parte 3.
- **Pixel:** ha la 1.4.0 pubblicata (stesso sha256), installata il 25/12/2026 sopra la build di prova.
- **Dopo la 1.4.0:** snap a calamita, `docs/unita/18-snap/piano.md`.
- **Serve Mirko:** backup della chiave; prima foto del quadro nuovo a tela bianca.
- Bug in TDD: prima il test rosso, poi la correzione. Suite completa a fine blocco.

## Ripresa (notte del 22/12/2026)
Branch `fix/prove-pixel`, **unito** a `develop` il 23/12/2026. Mirko lavora di giorno: si prova insieme la sera.

**Fatto da Claude nella notte (emulatore):**
- Release: build, `controlla-dex.sh`, scatto con ramo `LOCKED`, nessun crash.
- Aggiornamento staging: 1 → 2 con «Aggiorna ora» (atteso dopo adb), 2 → 3 **da solo** uscendo dall'app; quadri conservati. Sul Pixel resta da provare.
- Pannello overlay reso più basso: a densità 450 con barra a tre tasti copriva l'8% della tela, ora il 3% (a 420 zero).
- Testi su Blocco automatico: «apri Impostazioni e cerca «Blocco automatico»», così non dipendono dal nome del menu. README 09 e 10 aggiornati.
- `CaptureTest` richiede la fotocamera `virtualscene`: con `emulatore.sh camera-emulata` fallisce (atteso).
- **23/12, Pixel:** ventesimo scatto ok, `ae=1 awb=1`: criterio della feature 1 raggiunto (20 su 20). Tutte le 21 foto copiate in `testdata/` e verificate con sha256. Token al 35%.

Con il Pixel collegato usare sempre `ANDROID_SERIAL=emulator-5554`; test strumentati con `adb -s emulator-5554 shell am instrument -w it.mirkolorusso.paintlapse.test/androidx.test.runner.AndroidJUnitRunner`, non con `connectedDebugAndroidTest` (svuotano il database: ultimo giro 59 su 59 OK, con il pannello nuovo).

**Con Mirko, la sera:** (0) ricordargli di controllare i token con `/usage` (33% nella notte del 22/12, reset il 27/12 alle 15; oltre il 60% si tiene il resto per rilascio e consegna; feature 2 dopo il 27); (1) fatto; (2) release sul Pixel: richiede di disinstallare la debug, che cancella i quadri di prova → foto copiate prima e **ok esplicito di Mirko**; (3) GitHub Releases di `mloru/paintlapse` (deciso da Mirko: niente repository separato, quello del codice resta pubblico), `updateManifestUrl` impostato, `rilascia.sh`, pubblicazione, aggiornamento 1 → 2 sul Pixel.

**Idee di Mirko (23/12, dopo l'uso sul Pixel):**
- Vedere le foto precedenti: fatto, unità 12.
- **Allineamento (feature 2) prima di Natale** se tempi e token bastano; si pubblica solo se raggiunge il criterio (< 2 px).
- **Autorizzazione di Mirko (23/12):** Claude può inviare a `mloru/paintlapse` `develop` e i tag dei rilasci senza chiedere ogni volta. La release su GitHub la pubblica Mirko; `master` resta suo.
- Versioni: semantic versioning in `versionName` (1.1.0 = funzione nuova, 1.1.1 = correzione); `versionCode` è un intero che cresce di 1 a ogni rilascio (1.0 = 1, 1.1.0 = 2).
- Release 1.0 sul Pixel: due scatti ok, `ramo LOCKED`. Tag `v1.0` e `develop` inviati a GitHub; la release va pubblicata a mano da Mirko.
- Generare il video (feature 3), scegliendo tra più transizioni, tra cui **stop-motion** (stacco netto tra le foto, senza dissolvenza): per Mirko forse è l'idea originale. Deciso: **stop-motion predefinito, dissolvenza selezionabile**. Dopo l'allineamento.

**Prova dell'aggiornamento sul Pixel (23/12, 1.0 → 1.1.0 da GitHub Releases):**
- Permesso «Installa app sconosciute» chiesto e concesso; download ok.
- Difetto: con la barra a tre tasti i pulsanti del banner finivano sotto la barra (`UpdateBanner` senza inset). Corretto in 1.1.1. Le prove precedenti usavano solo i gesti: provare sempre anche i tre tasti.
- **Play Protect** apre una sua finestra («app sconosciuta») e aspetta una risposta: al primo tentativo è partito il salvaschermo dopo 27 s, la finestra si è chiusa e l'installazione è stata rifiutata (`ABORTED`; l'app ripropone «Aggiorna ora»). Secondo tentativo: analisi accettata, esito «SAFE», ma installazione comunque rifiutata dopo ~20 s; terzo tentativo: installata senza domande (1.1.0, dati conservati). Ipotesi: una volta analizzato, quell'APK è riconosciuto anche sugli altri telefoni → installare ogni versione prima sul Pixel. Causa dei rifiuti: 30 s dopo l'ultimo tocco parte il salvaschermo, che chiude la finestra di Play Protect; dopo «sicura» sembra servire un'ultima conferma.
- **1.1.0 → 1.1.1:** controllo, download e avvio automatici ok; Play Protect chiesto di nuovo (file nuovo), scaduto; poi installata con «Aggiorna ora». Pulsanti del banner ora premibili (confermato da Mirko).
- **Feature 0 non ancora completa:** manca un aggiornamento senza alcun intervento. Prova da fare con la prossima versione: far analizzare l'APK a Play Protect su un **altro** dispositivo (prima vedere se l'emulatore ha Play Protect), poi vedere se sul Pixel si installa da solo. Se la finestra resta, spiegarla a lei alla consegna. Dopo un `ABORTED` i trigger automatici non riprovano quella versione: serve «Aggiorna ora».
- Stato: online 1.0, 1.1.0, 1.1.1 (versionCode 3); Pixel con la **release** 1.1.1 (niente più debug: per tornare alla debug andrebbe disinstallata).
- **Rimandati da Mirko (23/12) a domani sera o più avanti:** backup della chiave, decisione su Blocco automatico. Ricordarglieli prima della consegna.
- **1.3.0 pubblicata e verificata (24/12, versionCode 5):** video con «Salva nella galleria» e «Condividi», foto tagliate escluse salvo scelta di lei, barra del cavalletto fuori dalla tela, niente riga scura. Da provare con Mirko sul Pixel: video, galleria, WhatsApp, foto tagliata. Se qualcosa non va si consegna la 1.2.0.
- **Prove sul Pixel con la 1.3.0 (24/12):** video, galleria, WhatsApp e correzione dei bordi ok (riferito da Mirko). Dai log: 5 scatti nuovi, avvisi coerenti con la tela inquadrata, controllo al massimo in 6,6 s.
- **1.3.0, aggiornamento:** controllo e download da soli, installazione partita uscendo dall'app, ma Play Protect ha aperto la sua finestra e atteso circa 26 s una risposta. Il criterio della feature 0 (nessun intervento) resta aperto.
- **1.3.1 (versionCode 6):** tolto il limite di 12 s dopo il quale l'app tornava alla lista senza dire l'esito (rischio sull'A25, non visto sul Pixel); dopo 8 s compare «Non aspettare».
- **Restano:** `scripts/invia-rami.sh` provato solo con `--prova`; backup della chiave e Blocco automatico. L'A25 si prova solo alla consegna: scheda in `docs/consegna.md`.
- **Ricordare a Mirko, quando torna al quadro:** nel quadro «Il maialo» correggere una volta i bordi: «Foto» → «Bordi della tela» → alzare i due cerchi in basso sopra la barra di legno → «Salva». Le foto 5, 6 e 8 usciranno dal video (tagliate): si riammettono con «Usala lo stesso».
- Token settimanali al 38% (24/12), reset il 27/12 alle 15.
- **1.2.0 pubblicata nella notte del 23/12** (versionCode 4; video di prova approvati da Mirko; token settimanali al 37%). Da fare con Mirko la sera:
  (3) aggiornare il Pixel: i suoi scatti si raddrizzano da soli al primo avvio; provare uno scatto nuovo e «Bordi della tela»;
  (4) riprovare l'aggiornamento senza interventi. L'emulatore attuale non ha Google Play (niente Play Protect); c'è l'immagine `android-37.0/google_apis_playstore`, da provare per far analizzare prima l'APK.
- Provata la release (staging) come aggiornamento sopra la 1.1.1 su un secondo emulatore, AVD `PaintLapse_Release` (porta 5556): dati conservati, vecchi scatti elaborati.
- **Prossimo lavoro di Claude:** allineamento (feature 2) come 1.2.0, versionCode 4. Set di test: `testdata/2026-12-22-notte/` (20 foto). Si prova sull'emulatore; pubblicare solo se < 2 px.

**Ricerche (riassunti di ricerca web, pagine non aperte):**
- Blocco automatico: la guida Samsung italiana scrive «Impostazioni > Privacy e sicurezza > Blocco automatico», altre fonti «Sicurezza e privacy»: nome da controllare sull'A25. Attivo di serie sui telefoni usciti con One UI 6.1.1 o successive. Con Blocco automatico attivo le app installate fuori dagli store non si aggiornano. Da One UI 8.5 può riattivarsi da solo dopo 30 minuti: pesa sulla decisione «lasciarlo disattivato», controllare la versione di One UI sul suo telefono.
- Fotocamera principale: A25 sensore 1/2,76", f/1.8, pixel 0,64 µm; Pixel 10a 1/2", f/1.7, 0,8 µm. Pixel favorito con poca luce. Stabilizzazione ottica dell'A25: fonti discordi.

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
- **Backup dell'archivio dei rilasci:** includere `~/paintlapse-rilasci/` nei backup (insieme alla chiave). Contiene APK, manifest e `mapping.txt` di ogni versione data a lei: senza il `mapping.txt` giusto i crash della release non si leggono.
- **Giorno della prima installazione** (passi completi nel [README dell'unità 11](unita/11-script-rilascio/README.md)): (1)-(2) fatti: GitHub Releases di `mloru/paintlapse`, `updateManifestUrl` impostato; (3) `scripts/rilascia.sh --primo-rilascio 1 1.0 "Prima versione"` da `master`; (4) pubblicare con i comandi che lo script stampa e controllare con `scripts/controlla-pubblicazione.sh 1`; (5) sul Samsung: attivare Opzioni sviluppatore (7 tocchi su «Numero build») e Debug USB, autorizzare il PC, disattivare Auto Blocker solo per l'installazione, `adb devices` con **un solo** dispositivo, poi `adb install -r rilasci/1/paintlapse-1.0.apk`. **Regola: solo l'APK di `rilasci/<N>/`, mai Android Studio, mai `adb uninstall`.** Se compare `INSTALL_FAILED_UPDATE_INCOMPATIBLE`: fermarsi (disinstallare cancella tutti i dati). Al primo aggiornamento l'app chiede il permesso «Installa app sconosciute». Se riattivare Auto Blocker: vedi la decisione sopra (non scontato). A fine installazione disattivare il Debug USB.

## Note per le unità
- feature 2 e 4 (uso reale, da Mirko): lei scatta spesso con lampade puntate sulla tela o molto vicine. Attesi riflessi speculari sull'acrilico (zone bruciate che cambiano tra scatti), luce non uniforme centro/bordi, LED caldi. Impatti: allineamento (riflessi come falsi cambiamenti), normalizzazione Lab sul solo bordo (il bordo non rappresenta il centro), zone dimenticate (un riflesso bianco sembra tela vuota). Il set di test deve includere scatti con lampade vicine come le usa lei.
- feature 1 e 2 (uso reale, da Mirko, prove sul Pixel del 22/12/2026): si scatta a mano libera e da vicino, quindi un piccolo movimento sposta parecchio l'inquadratura (nei primi 4 scatti circa 3–4% della larghezza, stima a occhio). L'overlay è una guida, non deve pretendere la coincidenza: la precisione spetta all'allineamento. Due casi che l'allineamento non recupera: tela tagliata fuori dal bordo (serve margine attorno) e foto mossa (esposizione vista: 1/33 s con le lampade). Da valutare: avviso «foto mossa, rifai» subito dopo lo scatto.
- feature 2 e 4 (luce variabile, da Mirko, 22/12/2026): la stanza resta la stessa, ma la luce cambia molto tra sessioni: notte con tutte le luci accese davanti e dietro al quadro (condizione delle prove del 22/12), solo alcune accese, oppure giorno con poca luce naturale e luci spente. Cambiano colore, intensità, tempo di posa (di giorno a luci spente probabile più rischio di mosso) e **posizione delle ombre** (nelle foto del 22/12 un'ombra netta attraversa la tela a sinistra). Conseguenze: normalizzare sempre, anche con AE/AWB bloccati; una sola correzione globale non toglie ombre e gradienti, serve valutarne una locale; le soglie (mosso, zone dimenticate, score di allineamento) non vanno tarate solo sulle foto di stanotte. Set di test: almeno 3 condizioni (tutte le luci, solo alcune, giorno a luci spente).
- Prove sul Pixel 10a, 22/12/2026 (debug, notte): 19 scatti di «Quadrò con l'accento» tutti salvati a 1500×2000, a vista nessuno mosso; copiati in `testdata/2026-12-22-notte/` (1–13 tutte le luci, 14–19 mix di luci diverse, 12 e 18 inclinati, 13 e 17 vicini, 19 lontano). Overlay al 100% identico alla foto; anteprima e foto stessa scala. Scatta attivo dopo ~0,5 s, blocco prima dello scatto ~0,4 s. Tastiera, accento e apostrofo ok. **AE:** nello scatto il Pixel riporta `PRECAPTURE` e non `LOCKED`, ma tempo e ISO sono identici all'anteprima bloccata (14 su 14): ora conta come bloccato (`confirmedAgainst`). Le sessioni salvate prima della correzione hanno `ae=0`. **Mancano:** il ventesimo scatto (conferma anche la correzione AE, `ae=1`), scatti di giorno a luci spente (non bloccanti), uno scatto in release (cancella i dati della debug: farlo per ultimo), aggiornamento automatico.
- A25 (da Mirko, 22/12/2026): nitidezza, rumore, tempi di posa e colori visti finora sono del Pixel 10a, **non valgono per il suo telefono**: nessuna soglia va fissata su queste foto. Alla consegna, 2–3 scatti di controllo sull'A25 (nitidezza, «Foto salvata», riga in ⋮ → Aggiornamenti). Scatti di giorno: Mirko è via dalla mattina alla sera, quindi non bloccano la 1.0; si fanno in un giorno libero, prima di progettare la feature 2.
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
