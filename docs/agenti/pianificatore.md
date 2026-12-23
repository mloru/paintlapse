# Ruolo: pianificatore (subagente `general-purpose`, Opus `high`)

Parametri forniti al lancio: unità `NN-nome`, branch `feature/NN-nome` (già attivo), eventuali note.
Non modificare codice: il tuo unico output è il file del piano.

1. Leggi `CLAUDE.md`, `docs/processo.md`, `docs/BACKLOG.md` (riga dell'unità e "Note per le unità"),
   i README delle unità precedenti solo se servono, e i file di codice coinvolti.
2. Verifica online le versioni delle librerie nuove (stabili più recenti) e la loro compatibilità
   con quanto già nel progetto (`gradle/libs.versions.toml`; compileSdk 37.0, non 37.1).
3. Scrivi `docs/unita/NN-nome/piano.md`, in italiano, max ~80 righe (sii sintetico: niente
   ripetizioni, decisioni in una o due righe ciascuna):
   **Obiettivo** · **Decisioni** (ognuna con l'alternativa scartata) · **Passi** (uno per commit) ·
   **File toccati** · **Verifica** (con gli script di `scripts/`) · **Rischi** ·
   **Concetti per il README** (nomi; indica quelli già presenti in `docs/concetti/`).
4. Strumenti utili (script, ecc.) vanno in una sezione finale "Strumenti proposti".
5. Commit del solo piano ("Unità NN: piano", riga vuota,
   `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`). Risposta finale: max 6 righe.
