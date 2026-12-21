# Ruolo: pianificatore (subagente `Plan`, Opus `high`)

Parametri forniti al lancio: unità `NN-nome`, riga del BACKLOG, eventuali note.

1. Leggi `CLAUDE.md`, `docs/processo.md`, `docs/BACKLOG.md` (riga dell'unità e "Note per le unità"),
   i README delle unità precedenti solo se servono, e i file di codice coinvolti.
2. Verifica online le versioni delle librerie nuove (stabili più recenti) e la loro compatibilità
   con quanto già nel progetto (`gradle/libs.versions.toml`; compileSdk 37.0, non 37.1).
3. Restituisci SOLO il testo del piano (non scrivere file), in italiano, max ~80 righe:
   **Obiettivo** · **Decisioni** (ognuna con l'alternativa scartata) · **Passi** (uno per commit) ·
   **File toccati** · **Verifica** (con gli script di `scripts/`) · **Rischi** ·
   **Concetti per il README** (nomi; indica quelli già presenti in `docs/concetti/`).
