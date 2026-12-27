# 18 — Snap a calamita: piano

**Scopo:** mentre inquadra, lei vede il contorno della tela e sente quando coincide con lo scatto precedente. Un aiuto, mai un obbligo.
Idea di Mirko: «offrire resistenza» vicino alla posizione giusta, senza impedire il movimento.

## Come
1. **Bersaglio:** i 4 angoli della tela nell'ultimo scatto originale (lo stesso dell'overlay), con `CanvasDetector` una volta sola all'apertura.
2. **Dal vivo:** `ImageAnalysis` di CameraX (circa 640x480, solo il fotogramma più recente, fuori dal thread principale) → `CanvasDetector` → 4 angoli, smorzati nel tempo.
3. **Calamita:** classe pura `SnapTracker`, provata con test unitari. Distanza = scarto massimo tra angoli corrispondenti, in frazione del lato lungo.
   Si aggancia sotto una soglia (partenza: 1,5%), si sgancia sopra una più larga (3%): così non lampeggia. Le soglie si regolano sul Pixel con Mirko.
4. **Cosa si vede:** contorno sottile; agganciato diventa evidente e resta fermo sul bersaglio, con **un** colpetto di vibrazione. Nessuno scatto automatico, nessun punteggio.
5. **Se la tela non si riconosce** o c'è un bersaglio mancante: non compare nulla, tutto come oggi. Primo scatto: solo il contorno, nessuna calamita.
6. **Se il telefono non regge** anteprima + foto + analisi insieme (`bindToLifecycle` fallisce): si riprova senza analisi. Lo scatto viene prima di tutto.

## Da verificare subito, prima della UI
- Tempo di `CanvasDetector` su un fotogramma (va misurato; obiettivo: almeno 5 al secondo sull'A25, che è più lento del Pixel).
- Che il riconoscimento regga a 640 px sulle 20 foto di `testdata/` (oggi lavora già a 600 px di lato lungo).
- Che il blocco di esposizione allo scatto (`ExposureLocker`) funzioni ancora con il terzo flusso attivo.

## Test (rossi prima del codice)
- `SnapTracker`: entrata, uscita, zona intermedia che non cambia stato, tela persa per un attimo, una sola vibrazione per aggancio.
- Strumentati: riconoscimento sulle foto ridotte; la fotocamera si apre e scatta con l'analisi attiva; primo scatto senza calamita.

## Fuori da questa unità
L'anteprima che resta «attaccata» entro un piccolo margine: solo se, provando, il colpetto non basta.
