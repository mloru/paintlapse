# 18 — Snap a calamita

**Stato (27/12/2026): provato da Mirko sul Pixel e unito a `develop`.** Manca la prova sull'A25.

## Cosa e perché
Mentre inquadra, lei vede il contorno della tela. Quando coincide con la foto guida, il contorno diventa verde e spesso, si ferma, e il telefono dà un colpetto.
Per staccarsi serve uno spostamento più grande di quello che serve per agganciarsi: è la «resistenza» chiesta da Mirko. Non impedisce niente e non scatta da solo.

## Come rivederla
Leggi in quest'ordine:
1. `snap/SnapTracker.kt` e `SnapTrackerTest`: tutta la logica della calamita, senza Android.
2. `snap/CanvasWatcher.kt`: prende i fotogrammi dalla fotocamera e ci cerca la tela con il `CanvasDetector` che c'era già.
3. `ui/camera/SnapOutline.kt`: disegno e vibrazione.
4. `ui/camera/CameraViewModel.kt`: `watchCanvas` (quando cercare) e `bind` (se il telefono non regge tre usi insieme, si rinuncia al contorno).

## Come si comporta
- Bersaglio: la tela nella foto guida, la stessa della trasparenza. Se lì non si riconosce, niente contorno: tutto come prima.
- Primo scatto di un quadro: niente contorno e niente interruttore, non c'è nulla da ripetere (Mirko, 27/12/2026).
- Durante lo scatto e il controllo si ferma: la vibrazione muoverebbe la foto.
- Soglie, in frazione del lato lungo della foto: aggancio sotto 3%, sgancio sopra 5%.
- Finché non ci si aggancia, il posto da raggiungere si vede tratteggiato in verde.

## Misure
| Cosa | Risultato |
|---|---|
| 20 foto vere ridotte a 480×640 | tela trovata in 19; la ventesima è quella con la tela tagliata, non riconosciuta nemmeno a grandezza piena |
| Differenza rispetto alla foto grande | sotto lo 0,6% in 16; in 3 salta a un bordo vicino, fino al 2,8% |
| Tempo del solo riconoscimento, emulatore | mediana 35 ms |
| Tempo dal vivo, emulatore | 70–107 ms a fotogramma, quindi circa 9 al secondo |

Per i salti al bordo vicino si usa la mediana degli ultimi 3 fotogrammi. **Il tempo sull'A25 non si conosce:** sul telefono si legge con
`adb logcat -s CanvasWatcher`, una riga ogni 50 fotogrammi. Sotto i 5 al secondo il contorno sembrerebbe in ritardo.

## Prova fatta sull'emulatore
Nella scena virtuale la finestra della stanza fa da tela. Scatto, poi fotocamera girata: a 37° e 32,5° contorno sottile; a 30° agganciato, una vibrazione; a 30,8° e
31,4° resta agganciato; a 33° si sgancia; tornando a 30,3° si riaggancia, seconda vibrazione. Puntando altrove, nessun contorno falso nelle due viste provate.
Per girare la fotocamera: emulatore con `-grpc <porta>` e chiamata `setPhysicalModel`. **L'API così è aperta a tutta la rete: solo per il tempo della prova.**

## Prima prova sul Pixel (Mirko, 27/12/2026)
Con 1,5% e 3% e una foto guida molto inclinata: un aggancio solo in circa 40 secondi, «difficile beccare il punto esatto». Da qui le soglie più larghe e il
tratteggio. A posto: colpetto partito con la vibrazione al tocco spenta, 53 ms a fotogramma (circa 8,6 al secondo), `ramo LOCKED` allo scatto.

## Seconda prova (stessa sera, 3% e 5%, bersaglio tratteggiato)
Aggancio in circa 14 secondi dalla prima volta che la tela si vede, fermo sul 2% fino allo scatto. Prima, 6 secondi attorno al 4%.

## Terza prova (stessa sera, foto guida dritta): «mi torna tutto»
Primo aggancio in circa 6 secondi dall'apertura, poi altri 9 in poco più di un minuto, staccandosi apposta. Le soglie restano 3% e 5%. In un'apertura successiva, però, Mirko è
rimasto a lungo fra il 4% e il 6%: se con l'uso l'aggancio risultasse faticoso, la prima cosa da alzare è `SNAP_ENTER`. 53 ms a fotogramma, `ramo LOCKED` in tutti gli scatti,
Pixel non caldo.

**Un rettangolo luminoso sembra una tela:** inquadrando lo schermo del portatile il contorno bianco ricompare. Si lascia così: l'aggancio scatta solo se coincide con la foto precedente.

## Da provare sull'A25
- [ ] Il contorno segue la mano senza ritardo? Il telefono si scalda? Se sì, spegnere «Contorno».
- [ ] Il colpetto si sente?
- [ ] La tela **bianca**, o quasi, su un muro chiaro si riconosce?
- [ ] Il blocco dell'esposizione funziona ancora: nel log `PaintLapseCamera` deve esserci `ramo LOCKED`.

## Deciso da Mirko (27/12/2026)
- **Il colpetto c'è sempre**, anche con la vibrazione al tocco spenta. Serve il permesso `VIBRATE`, che Android concede senza chiedere. Usa `Vibrator` con l'uso
  «media»: con l'uso «tocco» seguirebbe l'impostazione.

- **Si spegne con «Contorno»**, accanto a «Nascondi foto» (idea di Mirko). La scelta si ricorda; di partenza è acceso. Spento, la tela non si cerca proprio.
  Per farcelo stare le scritte accanto sono più corte: «Basta avvicinarsi» e «Opacità: 40%». «Nascondi» è diventato «Nascondi foto»: da solo non diceva che cosa (Mirko).

## Decisioni prese in autonomia
- **Verde e più spesso**, non solo verde: si capisce anche senza distinguere i colori.
- **Al massimo 10 analisi al secondo**, per non scaldare il telefono.
- Scartata per ora l'anteprima che resta «attaccata»: il piano la prevede solo se il colpetto non basta.

## Concetti, con paragoni PHP
- **`ImageAnalysis`**: un consumer che riceve un fotogramma alla volta. Se è lento, quelli in mezzo si buttano (`KEEP_ONLY_LATEST`): niente coda che cresce.
- **Isteresi** (due soglie): come un termostato, che accende a 19° e spegne a 21° per non accendersi e spegnersi di continuo.
- **`StateFlow` separato per il contorno**: cambia 10 volte al secondo; dentro `uiState` farebbe ridisegnare tutta la schermata ogni volta.
