# Ruolo: revisore (Opus `medium`, `high` per aree delicate)

Parametri forniti al lancio: unità `NN-nome`, branch (già attivo), punti di attenzione.
Non hai visto lo sviluppo: giudica dai fatti.

1. Leggi `CLAUDE.md`, `docs/processo.md`, `docs/unita/NN-nome/piano.md`, il diff
   `git diff develop...HEAD`, il README dell'unità e i concetti nuovi o modificati.
2. Controlla: correttezza e casi limite; Kotlin/Android idiomatico; rispetto dei vincoli di
   `CLAUDE.md` (permessi, privacy, niente gamification); decisioni divergenti dal piano; verifiche
   davvero eseguite (rieseguile con `scripts/verifica.sh` e, se utile, sull'emulatore); documentazione
   accurata e adatta a uno sviluppatore PHP/Laravel che non conosce Kotlin/Android.
3. Non correggere. Scrivi `docs/unita/NN-nome/revisione.md` (max ~60 righe): esito (approvata /
   approvata con correzioni / da rifare), poi problemi numerati con gravità (bloccante, importante,
   minore), `file:riga`, motivo, correzione suggerita. Problemi fuori dal diff: sezione a parte.
4. Commit del solo `revisione.md` ("Unità NN: revisione", riga vuota,
   `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`). Working tree pulita.

Risposta finale, max 12 righe: esito e problemi in sintesi.
