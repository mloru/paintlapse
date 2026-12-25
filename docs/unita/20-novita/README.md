# 20 — Novità nell'app (per la prossima versione)

Dopo un aggiornamento la lista dei quadri mostra «Che cosa c'è di nuovo». In ⋮ → «Novità» ci sono tutte le versioni, con numero e data.

## Scelte
- **Una fonte sola:** `CHANGELOG.md`. La compilazione lo copia dentro l'app. Tenerlo aggiornato aggiorna anche l'avviso e la pagina.
- **Scritto per lei:** cosa può fare e dove lo trova. Niente parole tecniche.
- **Non si può dimenticare:** `ChangelogTest` legge il file vero e fallisce se una riga andrebbe persa; `rilascia.sh` si ferma se manca la voce della versione.
- **«In preparazione»** nell'app non compare.
- **Prima installazione:** nessun avviso. **Dalla 1.3.1**, che non segnava niente, si mostra solo la versione appena arrivata. Se si saltano versioni, si mostrano tutte quelle perse.
- L'avviso resta finché non si tocca «Ho capito», e compare solo sulla lista, mai sopra la fotocamera.

## Da leggere, in ordine
1. `news/Changelog.kt`: `parseChangelog` e `unseenReleases`. 2. `news/News.kt`. 3. `ui/news/NewsScreen.kt`. 4. In `app/build.gradle.kts`, `CopyChangelog`.

## Concetti, con paragoni PHP
- **Assets:** file messi nell'APK così come sono, come `resources/` in Laravel.
- **`CopyChangelog`** è un piccolo passo di build, come uno script in `composer.json`; Gradle lo rifà solo se il file cambia.
