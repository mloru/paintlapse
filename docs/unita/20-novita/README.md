# 20 — Novità nell'app (per la prossima versione)

Dopo un aggiornamento, in fondo alla lista dei quadri, un banner dice la nuova versione e ha i pulsanti «Novità» e «Ho capito». In ⋮ → «Novità» ci sono tutte le versioni, con numero e data.

## Scelte
- **Una fonte sola:** `CHANGELOG.md`. La compilazione lo copia dentro l'app. Tenerlo aggiornato aggiorna anche l'avviso e la pagina.
- **Scritto per lei:** cosa può fare e dove lo trova. Niente parole tecniche.
- **Non si può dimenticare:** `ChangelogTest` legge il file vero e fallisce se una riga andrebbe persa; `rilascia.sh` si ferma se manca la voce della versione.
- **L'ora** è sempre nel titolo del file, ma nell'app si vede solo se nell'elenco un'altra versione ha la stessa data (chiesto da Mirko).
- **«In preparazione»** nell'app non compare.
- **Un avviso solo** (chiesto da Mirko dopo la prova sul Pixel, 25/12/2026): prima c'erano una finestra e un banner, con due memorie diverse, e comparivano uno
  dopo l'altro. Ora la memoria è una, `UpdateRecord.lastLaunchedVersion`, che esiste dalla 1.0: si sa sempre da quale versione arriva.
- Con «Ho capito», o chiudendo le novità, l'avviso non torna fino al prossimo aggiornamento. Se non lo tocca, resta lì.
- **Prima installazione:** nessun avviso. Se si saltano versioni, si mostrano tutte quelle perse.

## Da leggere, in ordine
1. `news/Changelog.kt`: `parseChangelog` e `unseenReleases`. 2. `ui/update/UpdateViewModel.kt` (`news`) e `UpdateBanner.kt`. 3. `ui/news/NewsScreen.kt`. 4. In `app/build.gradle.kts`, `CopyChangelog`.

## Concetti, con paragoni PHP
- **Assets:** file messi nell'APK così come sono, come `resources/` in Laravel.
- **`CopyChangelog`** è un piccolo passo di build, come uno script in `composer.json`; Gradle lo rifà solo se il file cambia.
