# Unità 02 — revisione

Revisore: Opus 5.5, effort `high` per il punto R8. Diff: `git diff develop...HEAD` (esclusi gli script
arrivati col merge di develop, guardati solo di passaggio).

## Esito: approvata con correzioni
Navigazione, schermate e test sono corretti e idiomatici. Da correggere: la regola R8 (cura il sintomo,
non la causa) e la verifica della morte del processo, che lo script non faceva davvero.

## Verifiche rieseguite (emulatore API 36)
- `connectedDebugAndroidTest`: XML in `app/build/outputs/androidTest-results/connected/debug/` →
  `NavigationTest.listaToCamera…` eseguito, 1/1, 0 errori.
- Release di HEAD: lista → segnaposto → ruota (1 e 0) → BACK → lista → BACK → launcher, senza crash.
- Morte del processo **vera** (PID verificato sparito, vedi problema 2): il segnaposto torna, in debug e release.
- Release senza la regola: crash all'avvio riprodotto (`mc extends kotlin/collections/c`, inaccessibile).

## Problemi
1. **Importante — `app/src/main/keepRules/rules.keep:15`, `app/build.gradle.kts:55`.** La regola cura un
   sintomo. `packageScope` attiva la compilazione *parziale* di R8 (nel DSL di AGP 9.5.3:
   "Default (convention) value is `**`"): in questa modalità R8 ha spostato nel pacchetto radice
   `CollectionsKt__MutableCollectionsJVMKt` (→ `mc`), lasciando in `kotlin.collections` la superclasse
   package-private `CollectionsKt__CollectionsKt` (→ `c`). È un difetto di R8 in modalità parziale; senza
   `packageScope` R8 sposta tutta la catena e il problema non c'è. La regola copre solo
   `kotlin.collections`: oggi anche le parti di `StringsKt`, `SequencesKt` e `kotlinx.coroutines.flow.FlowKt`
   vengono spostate, e sono corrette solo per caso. Room, CameraX e WorkManager portano coroutine e altre
   facade, e un crash simile può comparire solo nel percorso che carica quella classe (per esempio
   l'aggiornamento), non all'avvio.
   Prove fatte (release, controllo del dex descritto sotto):
   | config | violazioni | APK | avvio + percorso + morte processo |
   |---|---|---|---|
   | HEAD (scope + regola) | 0 | 2,03 MB | OK |
   | scope, senza regola | 1 | 1,99 MB | crash |
   | scope senza `kotlin.**`, senza regola | — | 4,05 MB | OK |
   | **senza `packageScope`, senza regola** | **0** | **1,83 MB** | **OK** |
   **Correzione:** togliere la riga `packageScope` (resta `enable = true`) e la regola; aggiornare
   `build-debug-release-r8.md` (sezioni "Attenzione a packageScope" e "Caso reale") e la decisione nel
   README. È la configurazione standard di R8, quindi la più collaudata, e copre anche le unità future:
   le librerie portano le proprie regole keep. Effetto: R8 rinomina anche il codice dell'app (22 voci
   in `mapping.txt`). Conservare `mapping.txt` per ogni `versionCode` rilasciato, che serve già oggi per
   leggere gli stack trace delle librerie. Il comportamento di R8 su tutta l'app cambia: Mirko può ribaltare
   la scelta, ma in quel caso servono il controllo del dex a ogni release e una regola allargata a
   `kotlin.**Kt__**` e `kotlinx.**Kt__**`, che resta comunque incompleta.
2. **Importante — README:22 ("`riavvia-processo.sh` → resta il segnaposto").** La morte del processo non è
   stata provata davvero: `scripts/riavvia-processo.sh` esegue `am kill` 1 s dopo HOME, quando il processo
   non è ancora uccidibile. Il PID è rimasto lo stesso in 3 prove su 3; con 2 s di attesa `am kill`
   funziona. Il risultato vale lo stesso, perché l'ho riprovato correttamente (sopra), ma la frase va
   corretta e lo script sistemato (vedi "Fuori dal diff").
3. **Minore — `res/values/strings.xml:4`.** `%1$d sessioni` produce "1 sessioni". Usare
   `<plurals name="quadro_sessioni">` (`one`/`other`) con `pluralStringResource(R.plurals.quadro_sessioni, n, n)`.
   Con i dati finti non si vede, ma arriverà con l'unità 07 e insegna il pattern corretto.
4. **Minore — `PaintingListScreen.kt:30`.** Con l'edge-to-edge è più idiomatico
   `LazyColumn(contentPadding = innerPadding)` di `Modifier.padding(innerPadding)`: la lista scorre sotto
   la barra di sistema e l'ultimo elemento resta comunque raggiungibile.
5. **Minore — `NavigationTest.kt:19,29`.** Il nome ha un refuso ("SopravvivealRecreate") e mescola inglese e italiano.
   Dopo `pressBack()` conviene aggiungere `onNodeWithText(segnaposto).assertDoesNotExist()`. Il test copre il
   percorso del piano; `recreate()` simula il cambio di configurazione, non la morte del processo (si prova
   a mano).
6. **Minore — `docs/concetti/navigation3.md:18` e `kotlinx-serialization.md:7`.** Il primo dice che la
   deserializzazione delle chiavi usa la reflection e rimanda a un documento che non ne parla; il secondo
   dice "senza reflection". Chiarire: i serializer sono generati a compile time e le regole keep arrivano con
   le librerie (verificato in release, anche senza `packageScope`).

Nulla da segnalare su state hoisting, `rememberNavBackStack`, chiavi `@Serializable`, `items(key = …)`,
`strings.xml` e la pulizia di `Theme.kt`/`MainActivity`. La guardia `onBack` (`size > 1`) è innocua, e
alla radice il BACK esce dall'app. Versioni risolte coerenti (serialization-core 1.9.0, stdlib 2.2.20).

## Fuori dal diff
- `scripts/riavvia-processo.sh:7-8`: dopo HOME ripetere `am kill` ogni secondo (massimo ~15 s) finché
  `pidof` è vuoto; altrimenti uscire con errore. Stampare il PID prima e dopo.
- `docs/concetti/build-debug-release-r8.md:23` cita `proguard-rules.pro`, che non esiste: le regole stanno in
  `app/src/main/keepRules/rules.keep`.
- **Strumento proposto** `scripts/controlla-dex.sh`: estrae i `classes*.dex` dall'APK di release e li legge con
  `dexdump -l plain`. Segnala ogni classe la cui superclasse non è `public` (flag `0x1` assente) e sta in un
  altro pacchetto. Il controllo è statico e trova questi crash anche nei percorsi non provati a mano.
  Prototipo: `/tmp/claude-1000/s/458106791082/scratchpad/check_access.py` e `prova.sh`, nello scratchpad.
- `CLAUDE.md` assegna a Mirko Compose, ViewModel e test ("non scrivere codice"); qui li ha scritti
  l'implementatore, secondo il processo autonomo. Il README potrebbe indicare quei file come candidati da
  riscrivere o da fare propri.

## Esito delle correzioni
1. Tolti `packageScope` e regola keep (resta `enable = true`); release: `controlla-dex.sh` "dex OK", lista→segnaposto→rotazione→morte processo (PID sparito)→BACK senza crash. Aggiornati README e concetto R8; `mapping.txt` in BACKLOG.
2. README corretto; `riavvia-processo.sh` già sistemato (ripete `am kill`, stampa i PID).
3. `plurals` `quadro_sessioni` (one/other) con `pluralStringResource`.
4. `LazyColumn(contentPadding = innerPadding)`.
5. Test rinominato in snake_case, aggiunto `assertDoesNotExist()` dopo `pressBack()`; 1/1 passato.
6. Chiariti `navigation3.md` e `kotlinx-serialization.md` (serializer a compile time, regole keep dalle librerie).
Extra: `proguard-rules.pro` → `keepRules/rules.keep` nel concetto R8. Non fatto: nota su file di Mirko nel README (CLAUDE.md).
