# CLAUDE.md — App timelapse paint by numbers

## Cos'è
App Android personale, regalo di Natale 2026. Serve a una sola utente, che dipinge quadri
paint by numbers. A ogni sessione di pittura lei scatta una foto del quadro; a fine quadro
l'app monta un timelapse della tela che si riempie di colore.
Non è un prodotto: niente account, niente backend, niente analytics, niente store.

## Modalità di lavoro: lo sviluppatore vuole imparare
Mirko è uno sviluppatore PHP senior (Laravel, Symfony) che non conosce Kotlin né Android.
Questo progetto serve anche a impararli. Quindi:
- **Aree sue: non scrivere codice.** Interfaccia Compose, ViewModel e stato, Room, test unitari.
  Qui fai il reviewer: indica problemi e alternative idiomatiche, spiega il perché, ma lascia
  scrivere lui. Se chiede un esempio, mostralo su un caso diverso dal suo.
- **Aree delegate: scrivi pure il codice.** Aggiornamento automatico, encoding MediaCodec,
  pipeline OpenCV. Prima di scrivere spiega l'approccio in poche righe, e dopo elenca i punti
  che lui deve capire per poter mantenere quel codice.
- **Paragoni con PHP** quando aiutano: coroutine contro codice sincrono, null safety, data class
  contro DTO, Room contro Eloquent e migrazioni, ViewModel contro controller con stato,
  Compose contro componenti Blade e Livewire.
- **Prima il piano, poi il codice.** Per ogni passo proponi il piano e aspetta la conferma.
- **Passi piccoli e verificabili.** Ogni passo deve finire con qualcosa che gira sul Pixel.
- Kotlin idiomatico. Segnala quando lui scrive "PHP in Kotlin".

## Vincoli (non negoziabili)
- **Tutto in locale.** Foto, dati ed elaborazione restano sul telefono.
- **L'unica chiamata esterna è l'LLM** (feature 5) e riceve solo la tela ritagliata e
  raddrizzata, mai lo scatto originale con la stanza intorno. L'utente è diffidente verso l'AI:
  ogni invio deve essere esplicito e visibile.
- **Niente gamification**: niente streak, punteggi, notifiche o promemoria. È un hobby rilassante.
- **Dispositivo di destinazione**: Samsung Galaxy A25 con Android 16 (API 36). Sviluppo e test su
  Pixel 10a con Android 17 e su emulatore API 36. `applicationId`: `it.mirkolorusso.paintlapse`. Nome visualizzato: PaintLapse.
- **Distribuzione** solo via `adb install`. Su Samsung, Auto Blocker va disattivato temporaneamente.
- Interfaccia in italiano.

## Rilasci e aggiornamenti
- Niente Play Store. La prima installazione avviene via `adb install`, gli aggiornamenti successivi
  li fa l'app da sola (feature 0).
- `applicationId` e chiave di firma di release sono definitivi: se cambiano, gli aggiornamenti
  smettono di funzionare e l'utente perde i dati. Il keystore non va mai nel repository e ne va
  tenuta una copia di backup.
- Anche la build installata sul telefono dell'utente è firmata con la chiave di release, fin dal primo giorno.

## Stack
- Kotlin, Jetpack Compose, Material 3. minSdk 36 (Android 16: entrambi i telefoni coinvolti sono a questa versione o superiore,
  quindi nel codice non servono controlli di versione),
  targetSdk all'ultima versione stabile.
- CameraX (Preview + ImageCapture) con Camera2Interop per il blocco di AE e AWB.
- OpenCV per Android (dipendenza Maven `org.opencv:opencv`) per allineamento e confronto.
- MediaCodec + MediaMuxer per l'encoding H.264 (encoder hardware).
- Room per i metadati; immagini in `filesDir` (storage privato dell'app).
- Coroutines; WorkManager per le elaborazioni lunghe (allineamento, video).
- Nessuna libreria di dependency injection: per un'app così basta la DI manuale.

## Modello dati
- `Painting`: id, titolo, dataInizio, dataFine (nullable), stato (IN_CORSO | FINITO),
  path della foto di riferimento (il primo scatto, cioè la tela vuota), angoli della tela.
- `Session`: id, paintingId, timestamp, path dello scatto originale, path dello scatto
  allineato, qualità dell'allineamento (score), note facoltative.

## Pipeline immagini
1. **Ridimensionamento.** Appena scattata, la foto va ridotta a circa 2000 px sul lato lungo
   (il sensore da 50 MP produce file da 12,5 MP).
2. **Ritaglio della tela (solo sul primo scatto).** Trovare i 4 angoli (soglia di Otsu,
   chiusura morfologica, contorno più grande, convex hull, approxPolyDP) e raddrizzare con
   `warpPerspective`. L'utente può correggere gli angoli trascinandoli a mano.
3. **Allineamento degli scatti successivi al riferimento.** Feature ORB (circa 5000),
   matching con ratio test, omografia con RANSAC; poi rifinitura con
   `findTransformECC` (MOTION_HOMOGRAPHY) su immagini ridotte in scala di grigi.
   Se lo score è basso, l'app chiede all'utente di rifare lo scatto invece di salvare un
   fotogramma storto.
4. **Normalizzazione della luce.** Se non è stato possibile bloccare AE e AWB, uniformare
   media e deviazione standard per canale in spazio Lab rispetto al riferimento, usando
   solo i pixel del bordo esterno della tela.

## Feature, in ordine di priorità
La versione 1.0 (Natale 2026) contiene solo le feature 0 e 1. Le altre arrivano come aggiornamenti.
L'utente ha già un quadro in corso: l'app le servirà dal kit successivo.

### 0. Aggiornamento automatico (versione 1.0)
- Manifest JSON statico (`versionCode`, `versionName`, `apkUrl`, `sha256`, `notes`) pubblicato
  insieme all'APK in un repository GitHub pubblico dedicato ai soli rilasci.
- Il controllo avviene all'avvio dell'app e una volta al giorno con WorkManager (solo con rete non a consumo).
- Download nella cache, verifica dello SHA-256, installazione con una sessione `PackageInstaller`
  con `setRequireUserAction(USER_ACTION_NOT_REQUIRED)`. Permesso `REQUEST_INSTALL_PACKAGES`.
- Il primo aggiornamento dopo l'installazione via ADB richiede una conferma; i successivi no.
- Se l'installazione fallisce (permesso negato, Auto Blocker Samsung attivo), l'app lo dice
  chiaramente in italiano e spiega cosa fare. Non deve riprovare in silenzio all'infinito.
- **Criterio di completamento:** sul Pixel, una build 2 pubblicata nel repository viene
  installata da sola sopra la build 1 senza intervento.

### 1. Scatto con overlay (versione 1.0)
- Lista dei quadri e pulsante "Nuovo quadro". Il primo scatto è la tela vuota.
- Nella schermata di scatto, l'ultimo fotogramma allineato è sovrapposto all'anteprima con
  opacità regolabile (default 40%).
- All'apertura della fotocamera si verifica `CONTROL_AE_LOCK_AVAILABLE` e
  `CONTROL_AWB_LOCK_AVAILABLE`. Se sono disponibili, si bloccano dopo la messa a fuoco;
  se no, si ripiega sulla normalizzazione al punto 4 della pipeline. Va registrato quale
  dei due rami è stato usato, perché sull'A25 non si potrà provare prima della consegna.
- **Criterio di completamento:** 20 scatti dello stesso quadro, fatti a mano libera,
  vengono tutti salvati con l'overlay funzionante.

### 2. Allineamento (primo aggiornamento)
- Pipeline ai punti 3 e 4, eseguita in un worker subito dopo lo scatto.
- **Criterio di completamento:** sul set di test (vedi sotto), lo spostamento residuo
  tra fotogrammi consecutivi resta sotto i 2 px a 1080 px di altezza.

### 3. Video timelapse (prima che lei finisca il quadro successivo)
- Formato 1080 px di altezza, proporzioni della tela, 30 fps, H.264, yuv420p.
- Tempi: tela vuota 1,2 s; per ogni sessione una dissolvenza di 0,4 s (smoothstep)
  seguita da 0,45 s di fermo immagine; quadro finito 2,5 s.
- Condivisione tramite FileProvider e Intent di condivisione (WhatsApp).
- **Criterio di completamento:** il video si riproduce nella galleria Samsung e su WhatsApp.

### 4. Zone dimenticate
- Confronto tra il fotogramma allineato più recente e il riferimento (la tela vuota).
- Una zona è "non dipinta" se: la differenza in Lab rispetto al riferimento è piccola
  E la texture locale (varianza del Laplaciano) è simile a quella della tela vuota, con
  i contorni stampati e i numeri ancora visibili.
- Attenzione ai colori molto chiari (bianco, panna): il solo confronto del colore li
  scambia per tela vuota.
- Le componenti connesse sopra un'area minima vengono evidenziate sull'immagine,
  con zoom e pan.

### 5. Più avanti
- **Scheda del quadro**: date, numero di sessioni, palette estratta (k-means, circa 12 colori),
  timelapse.
- **Suggerimenti a fine quadro**, una sola volta e solo su richiesta: l'LLM con visione riceve
  le tele ritagliate dei quadri finiti, descrive i gusti dell'utente, cerca kit simili sui
  siti dei 2–3 marchi che compra e motiva ogni proposta in una riga. Ogni link va
  verificato con una richiesta HTTP prima di mostrarlo. La chiave API ha un limite di spesa.

## Test
- **Set per l'allineamento:** 15–20 foto dello stesso quadro già finito, scattate da
  angolazioni e con luci leggermente diverse. Va in `testdata/` ed è escluso da git.
- I test unitari della pipeline girano come test strumentati sul Pixel, usando le immagini
  del set di test.
- Prima di ogni tappa: build di release installata con `adb install -r`.

## Cose da non fare
- Non aggiungere permessi che non servono (niente posizione, contatti, rete in background).
- Non salvare foto nella galleria pubblica: solo il video esportato, e solo quando
  l'utente lo condivide.
- Niente analytics né crash reporting verso servizi esterni.