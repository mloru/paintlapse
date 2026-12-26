# Diario: prove e decisioni passate

Spostato qui dal backlog il 26/12/2026, testo invariato. Serve per ricostruire il perché di una scelta: le cose ancora da fare stanno in [BACKLOG.md](BACKLOG.md).

## Appunti (notte del 22/12/2026)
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

## Voci chiuse di «Serve Mirko»
- Da sapere per la feature 2 (emerso nel piano 09): il blocco AE/AWB vale dentro un singolo scatto, non tra sessioni diverse (giorni e luci diverse). Quindi non rende confrontabili le sessioni: probabilmente conviene normalizzare la luce sempre, non solo quando il blocco manca. Da decidere quando si progetta la feature 2.
- **Giorno della prima installazione** (passi completi nel [README dell'unità 11](unita/11-script-rilascio/README.md)): (1)-(2) fatti: GitHub Releases di `mloru/paintlapse`, `updateManifestUrl` impostato; (3) `scripts/rilascia.sh --primo-rilascio 1 1.0 "Prima versione"` da `master`; (4) pubblicare con i comandi che lo script stampa e controllare con `scripts/controlla-pubblicazione.sh 1`; (5) sul Samsung: attivare Opzioni sviluppatore (7 tocchi su «Numero build») e Debug USB, autorizzare il PC, disattivare Auto Blocker solo per l'installazione, `adb devices` con **un solo** dispositivo, poi `adb install -r rilasci/1/paintlapse-1.0.apk`. **Regola: solo l'APK di `rilasci/<N>/`, mai Android Studio, mai `adb uninstall`.** Se compare `INSTALL_FAILED_UPDATE_INCOMPATIBLE`: fermarsi (disinstallare cancella tutti i dati). Al primo aggiornamento l'app chiede il permesso «Installa app sconosciute». Se riattivare Auto Blocker: vedi la decisione sopra (non scontato). A fine installazione disattivare il Debug USB.
