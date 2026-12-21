# Unità 07 — lista reale + «Nuovo quadro»

## Obiettivo
La lista mostra i quadri del database (`PaintingRepository`) tramite un ViewModel con `StateFlow`; sparisce `FakePaintings`.
Un pulsante «Nuovo quadro» chiede il titolo, crea il quadro `IN_CORSO` e apre la schermata fotocamera di quel quadro.
Stato vuoto gentile; il banner aggiornamenti resta in fondo. Criterio: un quadro creato compare in lista e sopravvive a
rotazione e morte del processo, anche nella release con R8. Nessuna libreria nuova (versioni invariate, nulla da verificare).

## Decisioni
- **Riga della lista:** titolo; sotto «Iniziato il 3 dic 2026 · 12 sessioni»; etichetta «Finito» solo per `FINITO` (in 1.0
  nessuno lo è, ma costa una riga). Data: `Instant` → `LocalDate` nel fuso del telefono, `DateTimeFormatter.ofLocalizedDate(MEDIUM)`.
  Scartato: mostrare «In corso» su ogni riga (rumore, sono tutti in corso).
- **Conteggio sessioni con una query di proiezione:** `PaintingDao.observeOverviews()` = `painting LEFT JOIN session … GROUP BY`
  in una data class `PaintingOverview` (non è un'entità: **nessun cambio di schema**, `1.json` intatto). Room osserva entrambe le
  tabelle: la 08 aggiornerà il conteggio da sola. Stesso ordinamento di `observeAll`. Scartati: `@Relation` con tutte le sessioni
  (carica righe inutili) e N query per riga.
- **La UI usa `PaintingOverview` direttamente.** Scartato un modello UI separato con mapping: cerimonia senza beneficio oggi.
- **Niente miniatura in 1.0-07:** la foto arriva con la 08 e caricarla bene (decodifica ridotta, cache) è lavoro a sé. Nessuna
  predisposizione (YAGNI): `ListItem` ha già lo slot `leadingContent`. Scartato: segnaposto grigio (spazio sprecato).
- **`PaintingListViewModel(repository)`**, creato con `viewModelFactory` come `rememberUpdateViewModel`, scoping per voce Nav3
  (decorator già presente). `uiState = repository.observeOverviews().map { Loaded(it) }.stateIn(viewModelScope,
  WhileSubscribed(5_000), Loading)`. `Loading` evita il lampo dello stato vuoto all'avvio. Scartato `Eagerly` (query attiva anche
  con la camera aperta).
- **Creazione e navigazione:** `create(title)` lancia in `viewModelScope` (sopravvive alla rotazione, non a `rememberCoroutineScope`)
  e mette l'id in un `StateFlow<Long?> openCamera`; la schermata lo consuma in un `LaunchedEffect` (naviga, poi `onCameraOpened()`).
  Scartati: callback passata al ViewModel (riferirebbe il back stack della composizione vecchia dopo una rotazione) e `Channel`
  (più concetti per lo stesso risultato). Doppio tocco: `create` ignorato se una creazione è in corso.
- **Back stack dopo la creazione:** `[PaintingList, Camera(id)]`: indietro dalla camera torna alla lista col quadro nuovo.
- **Dialog del titolo** (`NewPaintingDialog`, `AlertDialog` + `OutlinedTextField`): stato `aperto` e testo in `rememberSaveable`
  (reggono rotazione e morte del processo); tastiera con maiuscola iniziale, «Fatto» = Crea; max 60 caratteri (il campo non accetta
  oltre). **Titolo vuoto ammesso:** il placeholder mostra il predefinito «Quadro del 21 dicembre» e, se lei non scrive nulla, si usa
  quello. Scartato: «Crea» disabilitato finché è vuoto (ostacolo inutile per un'utente non tecnica). Funzione pura
  `normalizeTitle(input, fallback)` (trim, spazi multipli ridotti, vuoto → fallback) testata in JVM. Titoli duplicati ammessi.
- **Stato vuoto:** testo centrato, es. «Qui troverai i tuoi quadri. Quando inizi un nuovo kit, tocca «Nuovo quadro» e fotografa la
  tela ancora bianca.» Nessuna illustrazione.
- **FAB:** `ExtendedFloatingActionButton` «Nuovo quadro» con «+» testuale (niente `material-icons`, come in 05). Lo `Scaffold`
  lo posiziona sopra la `bottomBar` del banner.
- **Niente cancellazione né modifica in 1.0.** Cancellare richiede conferma, pulizia di `filesDir/paintings/<id>/` (esiste dalla 08)
  e non ha annulla: un tocco sbagliato perderebbe mesi di foto. Rinomina: sicura ma non richiesta. Rimandate a dopo la 1.0.
- **Titolo della schermata camera:** resta «Quadro N» (id); lo sistemerà la 08, che avrà comunque un ViewModel legato al quadro.
  Scartato: titolo nella chiave `Camera` (dato duplicato nel back stack salvato).

## Passi (un commit ciascuno)
1. `PaintingOverview` + `PaintingDao.observeOverviews()` + `PaintingRepository.observeOverviews()`; test in `PaintingDaoTest`
   (conteggio 0 e N, ordinamento, riemissione dopo `addSession`).
2. `PaintingListViewModel` (+ `normalizeTitle`, `PaintingListUiState`) e `rememberPaintingListViewModel()`; test JVM di `normalizeTitle`.
3. UI: `PaintingListScreen` con `uiState`, stato vuoto, FAB, `NewPaintingDialog`; rimosso `FakePaintings.kt`; anteprime con dati
   solo nell'anteprima; `strings.xml`.
4. `AppNavigation`: ViewModel, `openCamera` → `backStack.add(Camera(id))`.
5. Test strumentati: `PaintingListScreenTest` (stateless, `createComposeRule`: vuoto, riga con data e sessioni, «Finito», dialog
   vuoto → predefinito, trim, 60 caratteri, Annulla). `NavigationTest` riscritto: `@Before` svuota il DB reale dell'app
   (`container.database.clearAllTables()`, solo build debug di test), crea un quadro dalla UI → camera → `recreate()` → indietro →
   il quadro è in lista → `recreate()` → ancora lì.
6. README dell'unità e concetti.

## File toccati
`data/PaintingOverview.kt` (nuovo), `data/PaintingDao.kt`, `data/PaintingRepository.kt`; `ui/paintings/PaintingListViewModel.kt`,
`NewPaintingDialog.kt` (nuovi), `PaintingListScreen.kt`, `FakePaintings.kt` (rimosso); `navigation/AppNavigation.kt`;
`res/values/strings.xml`; test: `androidTest/.../data/PaintingDaoTest.kt`, `androidTest/.../ui/PaintingListScreenTest.kt` (nuovo),
`NavigationTest.kt`, `test/.../ui/paintings/NormalizeTitleTest.kt` (nuovo).

## Verifica
- `scripts/verifica.sh assembleDebug lint testDebugUnitTest connectedDebugAndroidTest` (schema invariato: `controlla-schema.sh` verde).
- `verifica.sh assembleRelease`, `controlla-dex.sh`, `installa.sh release`: stato vuoto (`screenshot.sh 07 vuoto`); `tocca.sh "Nuovo quadro"`,
  titolo con `adb shell input text` (solo ASCII), «Crea» → camera; indietro → riga presente; `ruota.sh 1/0`; `riavvia-processo.sh`
  → riga presente; secondo quadro col titolo vuoto → «Quadro del …». Dialog aperto con testo + rotazione → testo conservato.
  Banner aggiornamenti: con `reinstalla-staging.sh 1` + `prova-aggiornamento.sh 2 07` resta visibile sotto il FAB.
- Sul Pixel (con Mirko): tastiera italiana, accenti nel titolo, aspetto della lista.

## Rischi
- `clearAllTables()` nel test usa il DB reale dell'app di debug: sul Pixel cancella i quadri di prova (accettabile, mai sul Samsung;
  `verifica.sh` già rifiuta dispositivi non di sviluppo). Alternativa se crea problemi: nome del DB iniettabile in `AppContainer`.
- R8 e proiezione Room: codice generato, nessuna riflessione; si verifica con la release installata (prima vera Room in release).
- Evento di navigazione perso o ripetuto: coperto dal consumo esplicito (`onCameraOpened`) e dal `recreate()` nei test.
- FAB che copre l'ultima riga: `contentPadding` della lista con spazio extra in fondo.

## Concetti per il README
Estendere `viewmodel-e-stateflow.md` (presente): ViewModel con dati dal DB (paragone controller + Eloquent, ma «live»),
`stateIn`/`WhileSubscribed`, stato `Loading`, eventi di navigazione come stato. Nuovo `dialog-e-stato-form.md`: `AlertDialog`,
`TextField` controllato, `rememberSaveable`, validazione (paragone: form request Laravel ma lato client). Già presenti: `room.md`
(aggiungere la query di proiezione), `navigation3.md`, `composable-e-stato.md`, `test-strumentati-compose.md`, `strings-xml.md`.

## Strumenti proposti
- `scripts/scrivi.sh "testo"`: `adb shell input text` con escape di spazi e caratteri speciali (gli accenti non passano: avvisa).
