# SharedPreferences (poche chiavi persistenti)

File XML chiave/valore nello storage privato dell'app, per pochi valori semplici. Paragone PHP: una tabella
`settings(key, value)`, o più modestamente un array serializzato in un file di configurazione.

## Come lo usiamo (`update/UpdateRecord.kt`, `UpdateStore`)
- `context.getSharedPreferences("update_state", MODE_PRIVATE)`: lettura sincrona e veloce (il file è in memoria).
- Scrittura: `prefs.edit().putString(...).putLong(...).commit()`.
  - `apply()` scrive in modo asincrono e restituisce subito; `commit()` scrive e aspetta. Noi usiamo `commit()` perché
    l'esito di un'installazione può arrivare a un receiver in un processo che muore un attimo dopo.
- `UpdateStore` espone anche un `StateFlow<UpdateRecord>`: la UI osserva il flusso, non legge le preferenze.
- Gli enum si salvano per nome (`error.name`) e si rileggono con `valueOf` dentro `runCatching`: un valore sconosciuto
  (versione futura dell'app) diventa `null`, non un crash.

## Perché non DataStore
`DataStore` è il successore (asincrono, con Flow, transazionale) ma aggiunge una dipendenza e molta cerimonia per sei
valori. Quando arriverà Room (unità 06) i dati veri andranno lì; le preferenze restano per lo stato tecnico dell'app.
Il file è escluso dal backup (`allowBackup=false`): niente stato di aggiornamento su un telefono nuovo.
