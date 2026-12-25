# 16 — Copia di sicurezza e ripristino (per la prossima versione)

Disinstallando l'app, Android cancella la sua memoria privata. Qui quadri e foto si copiano in una cartella scelta da lei, da cui si recuperano.

## Come funziona
- ⋮ → «Copia di sicurezza» → «Scegli la cartella». Il selettore si apre su «Documenti»; l'app crea dentro la cartella scelta `PaintLapse copia` e tocca solo quella.
- Contenuto: `<foto originale>.jpg.copia` e un `indice-<ora>.json`. Niente fotogrammi allineati (si ricalcolano) né video.
- La copia si aggiorna 5 secondi dopo ogni modifica del database e all'avvio dell'app. Se non riesce, compare un avviso nella lista dei quadri.
- Dopo una reinstallazione si sceglie la stessa cartella: l'app riconosce la copia e chiede se recuperarla.

## Le regole che proteggono i dati
1. **Un'app vuota non sovrascrive mai una copia piena.** Ogni installazione ha un identificativo: se l'indice ne ha un altro, si può solo ripristinare.
2. **Un indice illeggibile non si tocca:** meglio nessuna copia nuova che perdere quella vecchia.
3. **Ordine di scrittura:** foto nuove → indice nuovo, riletto e confrontato → via il vecchio indice e le foto inutili. Interrotta a metà, vale la copia di prima.
4. **Ripristino tutto o niente:** foto in una cartella di appoggio, poi una transazione sola.
5. **Se manca una foto della copia** si recupera il resto e la copia vecchia resta com'è.

## Limiti
- Telefono perso = copia persa. Portarla ogni tanto sul computer; in backlog Google Drive.
- Foto e quadri eliminati nell'app spariscono anche dalla copia.
- Nel manifest c'è anche `hasFragileUserData`: disinstallando, Android dovrebbe chiedere se conservare i dati. **Non provato:** lo deve provare Mirko su un emulatore.

## Da leggere, in ordine
1. `backup/BackupManager.kt`: `backUp` e `restore`.
2. `backup/BackupFolder.kt`: l'interfaccia, poi `DocumentFolder`.
3. `androidTest/.../backup/BackupManagerTest.kt`: ogni regola qui sopra ha il suo test.

## Concetti, con paragoni PHP
- **`BackupFolder`** è come un disco di Flysystem in Laravel: il codice usa l'interfaccia, i test una cartella qualsiasi.
- **Storage Access Framework:** l'app non ha permessi sui file. Riceve l'accesso a una sola cartella, scelta da lei, come una chiave per una stanza sola.
- **`invalidationTracker.createFlow`** è come un observer di Eloquent sull'intera tabella: nessuna funzione deve ricordarsi di chiedere la copia.
- **`debounce`:** aspetta che le modifiche finiscano e fa una copia sola.
