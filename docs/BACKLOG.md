# Backlog

Tre sezioni: **[Da fare](#da-fare)**, **[Serve Mirko](#serve-mirko)**, **[Fatto](#fatto)**. Una voce finita si sposta da «Da fare» a «Fatto», non si lascia dov'è.
Processo: [processo.md](processo.md). Riepilogo per Mirko: [prossimi-passi.md](prossimi-passi.md). Prove e decisioni passate: [diario.md](diario.md).
Ogni unità ha la cartella `docs/unita/NN-nome/`.

## Da fare

### In corso o pronte da iniziare (Claude da solo)
- **Prossima versione, unita a `develop` il 01/01/2027, solo in locale** (Mirko: «grosso miglioramento rispetto alla 1.7.0», da tenere come punto fermo): unità dalla 26 alla 31.
  Provata da Mirko sul Pixel sopra la 1.7.0 (01/01/2027): dati intatti, video e avvisi a posto. Ne sono uscite due correzioni, da riprovare un attimo lì. Niente pubblicazione senza ok.
- **Correzioni del video più oggettive**: fatte e unite a `develop` in locale il 01/01/2027 (195 prove verdi). Dettagli nel README dell'unità 27.
- **Correzioni del video a scelta** (unità 29): fatte il 01/01/2027. Dettagli in `docs/unita/29-correzioni-a-scelta/README.md`.
- **Correzioni foto per foto** (unità 30): fatte il 01/01/2027, scelte nel database (versione 5). Dettagli in `docs/unita/30-correzioni-per-foto/README.md`.
- **Riflessi più veloci con molti scatti:** ogni foto si confronta con 16 altre. Con 19 foto circa 50 secondi sull'emulatore. Prima misurare sull'A25.
- **Da ricordare a Mirko quando si pubblica la 1.8.0** (l'ha chiesto lui): come dire a lei di mettere le lampade per Lucilla. Una a sinistra e una a destra, lontane, puntate di sbieco, mai vicino al telefono.
- **Avviso sui riflessi dopo lo scatto:** nella versione dopo la 1.8.0 (deciso con Mirko, 01/01/2027). Deve comparire solo per quelli che il video non toglie da solo. Esempi: seconda foto di Lucilla, foto del maiale.
- **Zone dimenticate e foto mosse** (osservazione di Mirko, 01/01/2027): sulle zone chiare si cercano righe e numeri stampati, e il mosso li sbiadisce; una zona dimenticata sembrerebbe dipinta. Serve una soglia di nitidezza più
  severa di quella del video, solo per quella funzione e solo sull'ultima foto, e la tela bianca sfocata allo stesso modo prima del confronto. Foto per fissarla: `testdata/2027-01-01-pixel-avvisi/`, da nitida (0,53) a mossa (0,19).
- **Altri controlli sulla foto appena scattata**, senza AI. «Mossa o sfocata» e «luce sbilanciata» ci sono (unità 28); mancano foto sbagliate apposta per fissare le altre soglie:
  - **Troppo scura o bruciata:** punti chiari della tela (153-205 nelle foto vere) e parte oltre 250 (sempre 0%).
  - **Riflessi:** confronto con le foto precedenti, come in `GlareRemover`. Non si può sulla prima foto né sulla pittura nuova.
  - **Tinta della lampada:** solo sulla tela bianca. Da sola non basta: di giorno rosso/blu era 0,6 sul Pixel, di sera 1,3-1,5.
  Tela tagliata e foto che non combacia ci sono già.

### Bloccate: servono foto, account o una scelta
- **Una zona, un colore** (idea di Mirko, 01/01/2027). In un paint by numbers ogni zona ha una tinta sola, e zone con lo stesso numero hanno la stessa: se una parte è più chiara o più scura del resto,
  è luce, non pittura. Servirebbe per riflessi e ombre presenti in **tutte** le foto, che oggi restano perché manca una versione pulita da cui copiare; poi anche per zone dimenticate e palette.
  1. Zone dai contorni stampati della prima foto (tela bianca), senza leggere i numeri: dentro ogni zona si uniforma la luce. Da provare con il quadro «Lucilla», appena ha qualche foto.
  2. Stesso colore fra zone diverse leggendo i numeri. Nelle foto salvate (2000 px) le cifre più grandi sono alte circa 7 px e le piccole illeggibili: servirebbe tenere la prima foto a piena risoluzione.
  Caso concreto (Mirko, 01/01/2027): la fascia marrone sotto il muso del maiale è biancastra al centro. Luminosità nel video 58 a sinistra, 89 al centro, 80 a destra; saturazione 0,54, 0,45, 0,52. Il riflesso si
  sposta: sinistra pulita nelle foto 1 e 4, destra nella 7, il centro in nessuna. In più si vede la trama della tela, a righe verticali. Misure: `verifiche/primo-quadro/biancastro.py`.
  **Prova sul PC (01/01/2027), da far vedere a Mirko:** tra una foto e l'altra la fascia ormai è ferma (al più 5 livelli su 255); restava il centro più chiaro. Togliendo lo schiarimento graduale dentro i confini
  della zona, la luminosità passa da 58-90 a 58-69. Su tutte le zone però ingrigisce il cielo, perché azzurri diversi sembrano una zona sola: va limitata alle zone scure e chiuse (9 nel maiale), dove il resto del quadro non cambia.
  Confronto: `verifiche/primo-quadro/esperimento/confronto-zona-un-colore.mp4`; codice: `livella-scure.py` lì accanto. **Fatta nell'app il 01/01/2027** (unità 31, cursore «Zone scure», spento di base), anche per la tinta. Resta da provarla su un altro quadro: `docs/unita/31-zone-scure/README.md`.
  Attenzione: il solo colore non basta a dire se due zone sono uguali. Nel maiale il 38 e il nero accanto differiscono di circa 3 livelli su 255 nella tinta, meno di un riflesso.
- **Luce uniforme nel video: resta l'ombra fissa (idea di Mirko, 25/12/2026).** Il cavalletto fa ombra in alto al centro del quadro. Già fatti: l'interruttore
  «Uniforma la luce» (unità 22), le ombre di passaggio (unità 23), quelle che restano fino all'ultima foto (unità 24) e i colori fra giorno e sera (unità 25).
  Mancano l'ombra presente in **tutte** le foto, i difetti di luce della prima e i colori veri (oggi tutto prende la tinta della prima foto). Sempre solo nel video, foto
  mai toccate, niente AI. Idea tecnica (correzione «flat field»): la prima foto è la tela bianca, quindi le sue differenze di luminosità sono luce e ombra, non
  pittura; tolti linee e numeri se ne ricava una mappa e si divide. Le foto dopo sono già portate alla luce della prima, quindi la mappa vale per tutte.
  **Il quadro nuovo è iniziato il 01/01/2027 dalla tela bianca: servono le sue prossime foto.** Rischio: se la prima foto non è bianca la mappa non vale.
- **Zone dimenticate, aggiunte approvate da Mirko (25/12/2026):** tocco su «È già dipinta» per togliere una segnalazione, che non torna più; testo prudente
  («Controlla questi punti»); solo su richiesta di lei, senza avvisi.
- **Copia automatica su Google Drive (chiesto da Mirko, 25/12/2026). Ricerca fatta: [google-drive.md](ricerche/google-drive.md); si può fare, servono una prova sul Pixel, un progetto Google Cloud e l'ok al vincolo.** Opzione in più nella schermata «Backup/ripristino», spenta di default, accanto alla
  cartella sul telefono: copre anche il telefono perso o rotto. **Cambia un vincolo di `CLAUDE.md`** («Tutto in locale», «l'unica chiamata esterna è l'LLM»):
  il vincolo si aggiorna quando si realizza. L'attivazione è una scelta esplicita di lei, che vede cosa parte (foto originali con la stanza intorno).
  Da verificare nella documentazione prima di progettare: accesso con l'account Google e permesso limitato ai soli file creati dall'app; se serve un progetto
  Google Cloud di Mirko e se l'accesso scade; se il selettore di cartelle di Android accetta Drive (probabilmente no). Solo con rete non a consumo.
  Si riusano formato e regole della copia locale (`backup/`, interfaccia `BackupFolder`).
- **Seguire il quadro di un'altra persona (idea di Mirko, 26/12/2026; non nell'immediato). Progetto fatto: [backend-condivisione.md](ricerche/backend-condivisione.md).** Un piccolo backend che, per ora, fa una cosa sola: chi dipinge condivide un quadro
  in lavorazione con un'altra persona che ha l'app, e questa ne segue i progressi. Sola lettura: non lo importa e non ci lavora come se fosse suo.
  **Cambia due vincoli di `CLAUDE.md`** («niente account, niente backend» e «Tutto in locale»): si aggiornano quando si realizza. Condivisione spenta di default, quadro per quadro,
  con la scelta esplicita di chi dipinge e la possibilità di smettere (le foto spariscono dal server).
  Da decidere: **Laravel o Kotlin/KMP**. Primo parere di Claude: Laravel, perché Mirko lo conosce e lo può mantenere da solo, e l'API è minuscola; in Kotlin (Ktor) si condividerebbero
  solo poche classi di dati; KMP serve soprattutto a condividere codice tra app, quindi avrebbe senso se arrivasse anche una versione per iPhone.
  Da decidere anche: dove ospitarlo e quanto costa; come si invita l'altra persona senza account (codice o link); se inviare solo la tela raddrizzata, senza la stanza intorno
  (consigliato); cifratura; niente notifiche né «mi piace» (vincolo «niente gamification»). Da valutare prima se basta una cartella condivisa su Drive, senza backend.
- **Suggerimenti a fine quadro** (feature 5 di `CLAUDE.md`): per ultimi.

### Da osservare con l'uso
- **Lucilla (gatto), prime due foto, 01/01/2027** (`testdata/2027-01-01-lucilla/`, dal telefono di lei): nessun avviso dopo lo scatto (nitidezza 0,56 e 0,49; luce 0,73, poi 0,89 della prima). Due riflessi di lampada nella
  seconda: sul verde a destra del petto e sul cuscino a sinistra. Con la terza foto vedere se «Riflessi» li toglie. «Zone scure» qui non cambia niente: il verde supera il 5% della tela.
- **Da osservare con il quadro nuovo:** bordi riconosciuti su una tela bianca; allineamento mentre la tela cambia davvero (le prove finora erano su un quadro
  quasi fermo); durata del controllo sull'A25; aggiornamenti con Blocco automatico.

### Regole decise
- **Versioni (deciso da Mirko, 25/12/2026):** dopo la 1.3.1 una versione sola, la 1.4.0. Anche per le prossime: il lavoro resta «In preparazione» nel changelog e prende il numero quando Mirko dice di
  pubblicare. In quel momento Claude gli ricorda le prove: `docs/prove-prossima-versione.md`. Sostituisce la divisione in 1.4.0 e 1.5.0.
- **Ordine deciso con Mirko (25/12/2026):** data nei video → scheda del quadro (anticipata: meno prove a mano) → novità nell'app → snap a calamita. Poi zone dimenticate (servono le foto del quadro
  nuovo dalla tela bianca), Google Drive, suggerimenti.
- Bug in TDD: prima il test rosso, poi la correzione. Suite completa a fine blocco.

## Serve Mirko
- **Google Drive:** vedere se il selettore di «Backup/ripristino» sul Pixel offre Drive; ok a cambiare il vincolo «Tutto in locale»; progetto Google Cloud. [Ricerca](ricerche/google-drive.md).
- **Seguire un quadro:** chi seguirebbe chi? Se è una coppia sola forse basta il video su WhatsApp. [Progetto](ricerche/backend-condivisione.md).
- [x] **Copia della chiave di firma: fatta** (detto da Mirko, 28/12/2026). Resta da togliere `keystore.properties` da Drive, se c'è ancora: lì accanto alla chiave c'è anche la password.
- Rivedere le unità fatte (vedi il README di ciascuna). `master` è fermo alla 1.7.0: il merge si fa a ogni rilascio.
- [x] **Vecchie prove sul Pixel (unità 03-05 e 07-10): chiuse** (ok di Mirko, 28/12/2026), perché coperte dall'uso e dai registri. Le quattro mai provate sono in [prove-prossima-versione.md](prove-prossima-versione.md), parte 2; quelle sul Samsung nella parte 3.
- Decidere su Auto Blocker del Samsung: se lei lo riattiva, ogni aggiornamento automatico verrà bloccato (l'app lo segnala). Opzioni: lasciarlo disattivato, oppure accettare di disattivarlo a ogni aggiornamento. Verificare sul Samsung i nomi dei menu nei testi.
- **Telefono di lei: solo la build release firmata con la chiave vera, installata con `adb install -r`.** Mai debug né staging, mai «Run» da Android Studio, mai `adb uninstall` né «Cancella dati». Motivo: una build con firma diversa non può aggiornare quella installata, e Android Studio propone «disinstalla e riprova». La disinstallazione cancella tutti i dati di PaintLapse (database dei quadri e tutte le foto), senza possibilità di recupero: niente backup su cloud e niente foto in galleria, per scelta. Le altre app e i dati del telefono non vengono toccati.
- **Backup dell'archivio dei rilasci:** includere `~/paintlapse-rilasci/` nei backup (insieme alla chiave). Contiene APK, manifest e `mapping.txt` di ogni versione data a lei: senza il `mapping.txt` giusto i crash della release non si leggono.

## Fatto

### Versioni pubblicate
- **1.7.0 (versionCode 10), 28/12/2026:** pubblicata e controllata online. Suite 171 su 171. Contenuto: «Uscito con la 1.7.0», qui sotto.
- **1.6.0 (versionCode 9), 27/12/2026:** pubblicata e controllata online; il Pixel si è aggiornato dall'app con una conferma. Suite 162 su 162. Contenuto: «Uscito con la 1.6.0», qui sotto.
- **Pixel:** ha la 1.7.0, aggiornata dall'app il 28/12/2026; quadri e foto a posto.
- **1.5.0 (versionCode 8), 25/12/2026:** girare foto e video (`docs/unita/21-rotazione/`). Pubblicata in fretta su richiesta di Mirko: provata su emulatore, non a mano sul Pixel.
- **1.4.0 (versionCode 7) pubblicata il 25/12/2026** e controllata online; provata da Mirko sul Pixel. Suite 130 su 130. Prove rimaste sull'A25: `docs/prove-prossima-versione.md`, parte 3.
- Le precedenti (1.0 – 1.3.1) sono in [CHANGELOG.md](../CHANGELOG.md) e nel [diario](diario.md).

### In `develop`, per la prossima versione
- **Ritmo del video** (chiesto da Mirko, 01/01/2027; `docs/unita/26-ritmo-video/`): Lento, Normale, Veloce o «Su misura».
- **Video più vivo** (`docs/unita/27-video-vivo/`), dai primi video veri: quadro finito non più spento, riflessi di passaggio tolti, via la striscia sotto la tela. Resta da valutare un consiglio
  sui riflessi nella schermata di scatto: per ora è nella nota di «Uniforma la luce».
- **Consigli per la prima e l'ultima foto** (01/01/2027): criteri che si controllano a occhio, quando si crea il quadro e quando si tocca «Segna come finito» (con «Scatta un'altra foto») e, in breve, sopra l'anteprima della fotocamera (interruttore «Consigli», acceso di suo).

### Uscito con la 1.7.0 (28/12/2026)
- **Snap a calamita** (idea di Mirko, 23/12/2026; `docs/unita/18-snap/`): contorno della tela che si aggancia alla posizione della foto precedente, con un colpetto. Si spegne con «Contorno». Provato sul Pixel il 27/12/2026, da provare sull'A25.
- **Colori pareggiati nel video** fra foto di giorno e di sera (`docs/unita/25-colori-video/`). Scritto e provato sul Pixel il 27/12/2026.
- **Ombra che resta fino all'ultima foto** tolta dal video, solo se è evidente (`docs/unita/24-ombra-ultime-foto/`). Scritta e provata sul Pixel il 27/12/2026.

### Uscito con la 1.6.0 (26-27/12/2026)
- **Allineamento: ombra netta e molta pittura nuova** non spostano più il fotogramma (`docs/unita/13-allineamento/README.md`, «Corretto il 27/12/2026»).
- **«Uniforma la luce» nel video**, acceso di default (`docs/unita/22-luce-video/`): spento, ogni foto ha la sua luce vera.
- **Ombre di passaggio tolte dal video**, contorni compresi, con «Uniforma la luce» acceso (`docs/unita/23-ombre-video/`). Provate sul Pixel e corrette il 27/12/2026: ombre del cavalletto, riflessi, foto tagliate.
- **Il video aspetta le foto in lavorazione** (`docs/unita/22-luce-video/`): prima le ultime potevano mancare senza avviso. Trovato da Mirko il 27/12/2026.
- **Prima foto a tela bianca consigliata**, con il motivo, in «Nuovo quadro» e sotto «Uniforma la luce».
- **Aggiornamenti:** niente download doppi e «Installa ora»; «non disponibile» distinto da «rete assente»; nome e novità prima di installare; un controllo a vuoto non
  nasconde più quello pronto. Dettagli: `docs/unita/05-aggiornamento-pianificazione/README.md`, «Aggiunte del 26/12/2026».
- **Recupero della copia un quadro alla volta**, senza doppioni se si interrompe: `docs/unita/16-copia-dati/`.
- **Foto guida:** mai una esclusa dal video (`docs/unita/10-overlay/`).
- **Ricerche:** [Google Drive](ricerche/google-drive.md), [backend per seguire un quadro](ricerche/backend-condivisione.md).

### Dopo la consegna
- **La disinstallazione non deve far perdere quadri e foto (chiesto da Mirko, 24/12/2026).** Scritta nel ramo `feature/copia-dati`, per la 1.4.0: copia in una
  cartella scelta da lei con ripristino (scheda: `docs/unita/16-copia-dati/`) e `hasFragileUserData`. Provato davvero da Mirko su un emulatore (25/12/2026): recuperato tutto.
  Poi, su sua richiesta, uno zip per quadro al posto dei file sciolti: anche il recupero dagli zip è provato da Mirko, 12 foto su 12 identiche.
  Finché la 1.4.0 non è sul telefono di lei, con una cartella scelta, lì resta vietato disinstallare.
- **Eliminare una foto, rinominare, segnare finito ed eliminare un quadro (chiesto da Mirko, 25/12/2026):** scritto, per la 1.4.0. Scheda: `docs/unita/15-gestione-quadri/`.
- **Data delle foto nel video: fatta** (25/12/2026, `docs/unita/17-data-video/`), per la 1.4.0. **Alla release ricordare a Mirko di controllare il carattere «A mano» sull'A25.**
- **Novità nell'app: fatto** (`docs/unita/20-novita/`; chiesto da Mirko, 25/12/2026; sostituisce «changelog non visibile dall'app»):** dopo ogni aggiornamento l'app mostra cosa c'è di nuovo,
  in parole semplici; una pagina «Cronologia aggiornamenti» (fino al 27/12/2026 si chiamava «Novità») elenca tutte le versioni con numero e data. Fonte unica `CHANGELOG.md`, da aggiornare a ogni versione. Nella 1.4.0.
- **Nuova icona: fatta** (25/12/2026, scelta da Mirko: «La tela intera», `docs/icona/`). Nel ramo della 1.4.0. Da vedere sul Pixel, anche con le icone a tema.
- **Prima foto a tela bianca: fatto** nella 1.4.0 (25/12/2026): promemoria quando si dà il nome al quadro e nella fotocamera. Per la luce uniforme quella foto va fatta sul cavalletto, con la luce di sempre.
- **Scheda del quadro: fatta** (25/12/2026, `docs/unita/19-scheda-quadro/`), per la 1.4.0. Con il quadro nuovo controllare che la tela non dipinta resti fuori dai colori. Idea approvata: Toccando un quadro: date di inizio e fine, numero di sessioni, video, colori principali;
  «prima e dopo» con un cursore da trascinare; cartolina da condividere (quadro, titolo, date, colori). Colori: circa 12, calcolati sul telefono
  dall'ultima foto raddrizzata, in una fila di pastiglie **larghe in proporzione a quanto quel colore occupa nel quadro** (idea di Mirko), con una
  larghezza minima per i colori rari. Attenzione: a quadro in corso il bianco della tela non dipinta conterebbe come colore. Niente ore, medie o record.

### Unità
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
