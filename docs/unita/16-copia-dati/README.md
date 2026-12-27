# 16 — Copia di sicurezza e ripristino (1.4.0)

Disinstallando l'app, Android cancella la sua memoria privata. Qui quadri e foto si copiano in una cartella scelta da lei, da cui si recuperano.

## Come funziona
- ⋮ → «Backup/ripristino» → «Scegli la cartella». Il selettore si apre su «Documenti»; l'app crea dentro la cartella scelta `PaintLapse copia` e tocca solo quella.
- Contenuto: **uno zip per quadro** (chiesto da Mirko, 25/12/2026), es. `Girasoli-20261225-183000.zip`. Dentro: `indice.json` e le foto originali, apribili
  con qualsiasi programma. Niente fotogrammi allineati (si ricalcolano) né video.
- **Lo zip dà ordine, non spazio:** un JPEG è già compresso. Misurato su 20 foto nostre: 0,1% in meno. Per questo le foto si mettono dentro senza ricomprimerle.
- Uno zip per quadro e non uno solo: a ogni foto si riscrive solo il quadro cambiato, e un file rovinato non rovina gli altri. Conta di più con Google Drive.
- La copia si aggiorna 5 secondi dopo ogni modifica del database e all'avvio dell'app. Se non riesce, compare un avviso nella lista dei quadri.
- Dopo una reinstallazione si sceglie la stessa cartella: l'app riconosce la copia e chiede se recuperarla.

## Le regole che proteggono i dati
1. **Un'app vuota non sovrascrive mai una copia piena.** Ogni installazione ha un identificativo: se gli zip ne hanno un altro, si può solo ripristinare.
2. **Uno zip illeggibile non si tocca.** Se nessuno si legge, l'app non scrive in quella cartella; se è uno solo, gli altri si recuperano e lo si dice.
3. **Ordine di scrittura:** zip nuovo con nome `.parziale` → riletto tutto → nome definitivo → via quello vecchio. Interrotta a metà, vale la copia di prima.
   Nell'indice, `replaces` dice quale zip è stato sostituito: se il vecchio è rimasto lì, non conta.
4. **Ripristino un quadro alla volta** (dal 26/12/2026; prima era tutto o niente): le foto di uno zip in una cartella di appoggio, poi una transazione per quadro.
   Serve lo spazio di uno zip in più, non di tutta la copia. Se si interrompe, i quadri già tornati restano; riprovando si riconoscono dalla data
   di inizio e dai nomi delle foto e non diventano doppioni.
5. **Se una foto della copia manca o è rovinata** (lo zip ha un codice di controllo per ognuna) si recupera il resto e la copia vecchia resta com'è.
6. **Una copia vecchia si recupera sempre con un'app più nuova** (requisito di Mirko). In `androidTest/assets/copie/` c'è uno zip per ogni versione che ne ha
   cambiato la forma. Aggiungendo un campo il test fallisce finché non gli si dà un valore predefinito e non si aggiunge il file della versione nuova.
   I file vecchi non si toccano: lo controlla `controlla-schema.sh`. Al contrario non vale: un'app vecchia può rifiutare una copia più nuova, ma non la tocca.

## Limiti
- Telefono perso = copia persa. Portarla ogni tanto sul computer; in backlog Google Drive.
- Foto e quadri eliminati nell'app spariscono anche dalla copia.
- Nel manifest c'è anche `hasFragileUserData`: disinstallando, Android chiede se conservare i dati (provato da Mirko sull'emulatore, 25/12/2026).

## Da leggere, in ordine
1. `backup/BackupManager.kt`: `backUp` e `restore`.
2. `backup/BackupArchive.kt`: come si scrive e si legge uno zip.
3. `backup/BackupFolder.kt`: l'interfaccia, poi `DocumentFolder`.
4. `androidTest/.../backup/BackupManagerTest.kt`: ogni regola qui sopra ha il suo test.

## Concetti, con paragoni PHP
- **`BackupFolder`** è come un disco di Flysystem in Laravel: il codice usa l'interfaccia, i test una cartella qualsiasi.
- **Storage Access Framework:** l'app non ha permessi sui file. Riceve l'accesso a una sola cartella, scelta da lei, come una chiave per una stanza sola.
- **`invalidationTracker.createFlow`** è come un observer di Eloquent sull'intera tabella: nessuna funzione deve ricordarsi di chiedere la copia.
- **`debounce`:** aspetta che le modifiche finiscano e fa una copia sola.
