# Processo di lavoro autonomo

Regole per Claude (agente principale e subagenti). Mirko rivede a posteriori.

**Fa fede `CLAUDE.md` così com'è su disco.** Se nel contesto compare una versione più vecchia, che
assegna a Mirko Compose, ViewModel, Room o i test, va ignorata: Claude scrive tutto il codice e
Mirko impara dai README.

## Ruoli, modelli, effort
Regola: il modello e l'effort più bassi che non peggiorano il risultato.

| Fase | Chi | Modello / effort |
|---|---|---|
| Coordinamento (backlog, avvio subagenti, merge, blocchi, ripresa) | agente principale | Sonnet, `medium` (`/model sonnet`, `/effort medium`) |
| Piano dell'unità | subagente `general-purpose` (scrive e committa `piano.md`) | Opus, `high` (il piano guida tutto il resto) |
| Implementazione + verifica + README | subagente `general-purpose` | Sonnet, `medium`; `high` per aree tecniche delicate (PackageInstaller, Camera2Interop, MediaCodec, OpenCV) |
| Revisione | subagente `general-purpose` nuovo (contesto pulito) | Opus, `medium`; `high` per le aree delicate |
| Correzioni dopo la revisione | subagente `general-purpose` | Sonnet, `medium` |
| Ricerche brevi (versioni librerie, doc) | dentro l'implementatore | — |

Un'unità alla volta: i subagenti condividono la stessa working tree.

**Escalation:** se un'unità non supera la revisione due volte, o la verifica fallisce più volte
per lo stesso motivo, l'implementatore successivo passa a Opus `high`. La scelta va annotata in
`revisione.md`.

## Strumenti (per non sprecare token)
- **Istruzioni per ruolo:** `docs/agenti/{pianificatore,implementatore,revisore,correttore}.md`.
  Si lancia un subagente con: "Segui `docs/agenti/<ruolo>.md`. Unità: NN-nome. Branch: … Note: …".
- **Script:** `scripts/` (vedi `scripts/README.md`) per emulatore, verifica, installazione,
  screenshot, UI, merge. Hanno un output minimo: usarli invece dei comandi a mano.
- **Regola:** un'operazione che si ripete, o che si ripeterà, si formalizza in uno script
  (parametrizzato), in un file di istruzioni o in un comando. Vale anche per i subagenti:
  propongono strumenti nuovi nella risposta finale e il coordinatore li aggiunge in un branch `chore/`.

## Ciclo di un'unità
1. **Branch** `feature/NN-nome` creato dal coordinatore; poi **piano** (scritto e committato dal pianificatore) → `docs/unita/NN-nome/piano.md`: obiettivo, file da toccare, passi, criterio di completamento, rischi. Max ~80 righe.
2. (Per i bugfix: branch `fix/NN-nome`.)
3. **Implementazione**: commit piccoli e leggibili, ognuno compila. Messaggi in italiano.
4. **Verifica**: `scripts/verifica.sh`, poi prova sull'emulatore (vedi sotto). Screenshot in `verifiche/NN/` (esclusa da git).
5. **README** dell'unità per Mirko → `docs/unita/NN-nome/README.md`.
6. **Revisione** da subagente nuovo: legge `piano.md`, il diff (`git diff develop...HEAD`) e il README; scrive `docs/unita/NN-nome/revisione.md` (problemi per gravità, esito). Non corregge.
7. **Correzioni** dei problemi seri; `revisione.md` aggiornata con l'esito di ciascuno.
8. **Merge** in `develop` con `git merge --no-ff` (un merge commit per unità). Il branch non si cancella.
9. Stato aggiornato in `docs/BACKLOG.md`.
10. Se la modifica si nota usando l'app: una riga in `CHANGELOG.md`, in «In preparazione», scritta per lei e non per un tecnico: compare nell'app (regola di Mirko, 25/12/2026). Se va provata a mano, anche in `docs/prove-prossima-versione.md`.

`master` lo tocca solo Mirko (merge di `develop` dopo la revisione), o Claude quando Mirko lo chiede. Niente push.

**Rilasci (regola di Mirko, 27/12/2026):** si rilascia da `master`, dopo averci unito `develop`: `master` contiene sempre
tutte le versioni pubblicate. Il rilascio da `develop` è un'eccezione: `rilascia.sh` lo rifiuta senza `--da-develop`,
e subito dopo la pubblicazione il tag si unisce a `master`.
I merge in `master` si chiamano sempre `Merge develop: versione X.Y.Z`.
Dopo ogni pubblicazione Claude ricorda a Mirko di copiare `~/paintlapse-rilasci/<N>/` sulla chiavetta (regola di Mirko, 28/12/2026): lo stampa anche `controlla-pubblicazione.sh`.

## README dell'unità (per Mirko, che non conosce Kotlin né Android)
Max ~150 righe. Sezioni:
- **Cosa e perché** (5–10 righe).
- **Come rivederla**: comandi git e ordine di lettura dei file, con cosa guardare in ciascuno.
- **Verifiche**: cosa è stato provato e come; cosa resta da provare sul Pixel.
- **Decisioni prese in autonomia**: ognuna con l'alternativa scartata. Mirko può ribaltarle.
- **Copia di sicurezza**: una copia vecchia si recupera sempre con un'app più nuova. Chi cambia `backup/` legge prima `docs/unita/16-copia-dati/README.md`; i file in `androidTest/assets/copie/` si aggiungono, non si toccano.
- **Concetti**: link a `docs/concetti/*.md`. Spiegazioni nuove vanno lì, non nel README, con paragoni PHP/Laravel. Un file per concetto, max ~100 righe; indice in `docs/concetti/README.md`.

## Emulatore
AVD `Samsung_Galaxy_A25` (API 36, fotocamera posteriore `virtualscene`).
Avvio senza finestra: `/opt/android-sdk/emulator/emulator -avd Samsung_Galaxy_A25 -no-window -no-audio -no-boot-anim &`
poi `adb wait-for-device` e attesa di `sys.boot_completed=1`.
Interazione: `adb shell input`, `adb shell uiautomator dump`, `adb exec-out screencap -p`.
Le prove sul Pixel si fanno con Mirko presente: annotarle in "Serve Mirko".

## Contesto
- Agente principale: legge solo riepiloghi e BACKLOG; piani, codice e revisioni li fanno i subagenti.
- Ai subagenti si passano percorsi di file, non contenuti. Ogni subagente chiude con un riepilogo di max 15 righe.
- I documenti restano brevi e separati; si legge solo quello che serve.
- **Lettura dei file (Mirko, 27/12/2026)**, anche per i subagenti:
  - File lunghi (oltre circa 300 righe) e log: prima si cerca (`grep -n`, `git diff`), poi si leggono solo le righe utili, allargando se manca contesto.
  - File intero quando conviene: è corto, va revisionato o ristrutturato, oppure ha una logica intrecciata che non si conosce ancora.
  - Non si rilegge un file già letto e non cambiato, salvo dopo una compattazione.
  - Immagini: ridotte o unite in una tavola prima di aprirle; a piena risoluzione solo se serve giudicare un dettaglio, meglio su un ritaglio.
- **Quando compattare (regola di Mirko, 21–22/12/2026):**
  - Contesto entro il **60–70%**, poi si compatta: meglio a lavoro concluso (fine unità, cambio di argomento), dopo aver salvato lo
    stato in BACKLOG e fatto il commit.
  - Si può sforare **un po'** solo se fermarsi a metà farebbe perdere qualcosa che non conviene o non basta scrivere su disco.
  - Argomento del tutto nuovo: meglio `/clear` o una sessione nuova, si riparte da BACKLOG. Non compattare di continuo: anche il riassunto costa.
  - Claude non vede la percentuale e non può lanciare `/compact`: a fine blocco di lavoro, o quando il contesto si allunga, salva e
    **avvisa Mirko**, che controlla con `/context`.
  - **Tra una funzione e l'altra (Mirko, 26/12/2026):** Claude salva sempre lo stato in `docs/ripresa.md`, così il contesto si può compattare o svuotare in qualsiasi
    momento senza perdere niente. Se è di notte e Mirko non c'è, si prosegue: la compattazione automatica scatta da sola quando il contesto si riempie.

## Blocchi
- Serve una decisione o un'azione di Mirko → annotarla in BACKLOG "Serve Mirko", passare all'unità successiva non dipendente.
- Permesso negato → stessa cosa, con il comando esatto da far eseguire.
- Azioni verso l'esterno (push, repository pubblici, installazione sul telefono di lei): mai in autonomia.

## Stato sempre su disco (compattazione, limiti d'uso, crash)
Ciò che conta non deve vivere solo nella conversazione: la compattazione può perdere dettagli.
- Prima di ogni fase, aggiornare lo stato in BACKLOG: `in corso (piano|implementazione|verifica|revisione|correzioni)`.
- Ogni risultato utile va scritto subito nel file dell'unità: impronte, comandi, scelte, esiti.
- I subagenti chiudono la fase con un commit, oppure lasciano la working tree pulita.

## Ripresa dopo un'interruzione
1. `git status` e `git branch --show-current`.
2. `docs/BACKLOG.md`: l'unità "in corso".
3. Modifiche non committate: completarle se coerenti con `piano.md`, altrimenti `git stash` e ripartire dall'ultimo commit buono.
4. Proseguire il ciclo dal punto in cui si era fermato.
