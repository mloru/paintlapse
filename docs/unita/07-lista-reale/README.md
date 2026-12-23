# Unità 07 — lista reale + «Nuovo quadro»

## Cosa e perché
La lista mostra i quadri dal database (sparisce `FakePaintings`). Il pulsante «Nuovo quadro» chiede il titolo, crea il
quadro `IN_CORSO` e apre la sua camera; tornando indietro il quadro è in lista. Titolo vuoto ammesso: diventa «Quadro del
21 dicembre». Stato vuoto con una frase gentile; il banner degli aggiornamenti resta in fondo. Nessuna libreria nuova,
nessun cambio di schema (`1.json` intatto). Niente cancellazione/rinomina/miniature in 1.0.

## Come rivederla
`git log --oneline develop..HEAD`, poi:
1. `data/PaintingOverview.kt`, `PaintingDao.observeOverviews()` (JOIN + GROUP BY), `PaintingRepository.observeOverviews()`.
2. `ui/paintings/PaintingListViewModel.kt`: `uiState` con `stateIn`, `openCamera` come stato, `create`, `normalizeTitle`.
3. `ui/paintings/PaintingListScreen.kt` (stateless: stato vuoto, riga, FAB) e `NewPaintingDialog.kt`.
4. `navigation/AppNavigation.kt`: il `LaunchedEffect` che consuma `openCamera`.
5. Test: `test/.../NormalizeTitleTest.kt`, `androidTest/.../ui/PaintingListScreenTest.kt`, `NavigationTest.kt`,
   `ResetAppDatabaseRule.kt`, nuovi test in `PaintingDaoTest.kt`.
6. `scripts/scrivi.sh` (già in `develop`, branch `chore/strumenti-testo`).

## ATTENZIONE: i test che svuotano il database reale
`NavigationTest` e `CameraPreviewTest` passano da `ResetAppDatabaseRule`, che chiama `clearAllTables()` sul database **vero**
dell'app installata (non su uno in memoria): serve per partire da una lista nota. Protezioni:
- `clearAllTables` esiste **solo** in `androidTest`: nel codice dell'app non c'è modo di invocarlo.
- I test strumentati partono solo con `verifica.sh connected*AndroidTest`, che esegue `solo_dispositivi_sviluppo`:
  emulatore o seriali in `scripts/dispositivi-sviluppo.txt`. Il Samsung di lei non ci va mai.
- La regola fallisce (`check`) se l'app installata non è `debuggable`: su release/staging non tocca nulla.
- Conseguenza: **sul Pixel di sviluppo i quadri di prova vengono cancellati a ogni run**. Non lanciarli con dati che servono.
Alternativa scartata: nome del database iniettabile in `AppContainer` (più codice di produzione solo per i test).

## Verifiche (emulatore API 36)
- `verifica.sh assembleDebug lint testDebugUnitTest connectedDebugAndroidTest`: OK, **34 test strumentati** (25 prima), JVM OK.
- `assembleRelease` + `controlla-dex.sh` OK; release installata (prima Room vera con R8): lista vuota, creazione, riga con data,
  sopravvive a `riavvia-processo.sh`, secondo quadro a titolo vuoto → «Quadro del 21 dicembre»; ordine: più recente prima.
- A mano: titolo con apostrofi e simboli della shell (`L'albero di Anna & Co (2) $HOME; ok`) salvato e mostrato; dialog aperto
  con testo + rotazione → testo conservato; dialog con testo + morte del processo → dialog e testo ripristinati.
- **Accenti**: `adb input text` non scrive caratteri non ASCII, quindi a mano non provati; `NavigationTest` crea un quadro
  «Girasoli d'estate è così» (`performTextInput`, che salta la tastiera) e lo ritrova dopo due `recreate()`. La tastiera italiana
  vera si prova sul Pixel.
- Banner aggiornamenti con staging (`reinstalla-staging.sh 1` + `prova-aggiornamento.sh 2 07`): visibile sotto il FAB
  (screenshot in `verifiche/07/`). Server fermato.

## Decisioni prese in autonomia
- **Niente etichetta nel campo del titolo**, solo il suggerimento «Quadro del 21 dicembre»: con l'etichetta M3 il suggerimento
  si vede solo a campo focalizzato (il test lo ha mostrato). Il titolo del dialog dice già cosa scrivere.
- **Date sempre in italiano** (`Locale.ITALIAN`), non nella lingua del telefono: l'interfaccia è solo italiana.
- `create(input, fallbackTitle)` normalizza nel ViewModel (il piano lasciava aperto dove); la schermata passa testo grezzo.
- `CameraPreviewTest` ora crea il suo quadro (`ResetAppDatabaseRule(seedTitle = ...)`) perché la lista finta non c'è più.
- I passi 3 e 4 del piano sono in un solo commit (`FakePaintings` rimosso: la navigazione doveva cambiare insieme per compilare).

## Da provare sul Pixel (con Mirko)
Tastiera italiana, accenti e apostrofo nel titolo, aspetto della lista e del FAB.

## Concetti
[viewmodel-e-stateflow.md](../../concetti/viewmodel-e-stateflow.md) (esteso) · [dialog-e-stato-form.md](../../concetti/dialog-e-stato-form.md) (nuovo)
· [room.md](../../concetti/room.md) (query di proiezione) · [test-strumentati-compose.md](../../concetti/test-strumentati-compose.md)
· già presenti: [navigation3.md](../../concetti/navigation3.md), [composable-e-stato.md](../../concetti/composable-e-stato.md), [strings-xml.md](../../concetti/strings-xml.md).
