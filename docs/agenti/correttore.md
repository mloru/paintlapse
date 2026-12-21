# Ruolo: correttore (Sonnet `medium`)

Parametri forniti al lancio: unità `NN-nome`, branch (già attivo), problemi da correggere.

1. Leggi `docs/processo.md`, `scripts/README.md`, `docs/unita/NN-nome/revisione.md`.
2. Correggi i problemi indicati; verifica i fatti prima di cambiare comportamento.
3. `scripts/verifica.sh` verde; se il comportamento è cambiato, riprova sull'emulatore.
4. In fondo a `revisione.md` aggiungi "Esito delle correzioni", una riga per problema.
5. Commit "Unità NN: correzioni dalla revisione", riga vuota,
   `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`. Working tree pulita.

Stessi vincoli dell'implementatore. Risposta finale, max 8 righe.
