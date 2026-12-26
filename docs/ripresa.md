# Ripresa: lavoro della notte del 26/12/2026

File provvisorio: si aggiorna alla fine di ogni punto e si cancella a lavoro finito. Dopo una compattazione si riparte **da qui**, senza rileggere la conversazione.

## Ordini di Mirko (26/12, prima di dormire)
- Fare **tutta la lista** qui sotto, da solo, senza aspettare risposte. **Non pubblicare niente**: niente tag, niente release. I punti 1-7 vanno in `develop`, lo snap resta nel suo ramo.
- **Alla fine togliere il blocco della sospensione** (vedi «Processi»): il coperchio è chiuso e il PC deve sospendersi.
- TDD: test rosso, correzione, verde; suite completa a fine blocco. Bug del punto 7 solo se il test lo conferma.
- Dopo ogni punto: commit, aggiornare questo file e il backlog (una voce finita passa da «Da fare» a «Fatto»).

## Lista
1. **«Installa ora» senza riscaricare: scritto** (`feature/aggiornamento-pronto`). Provato davvero su emulatore 5560: log «versione 2 già scaricata», installata, l'APK chiesto al server una volta sola.
   **Manca:** quando l'azione è `INSTALL_NOW` nascondere «Controlla ora» in `UpdateScreen` (deciso da Mirko: resta solo il pulsante per installare, ben distinguibile). «Installa ora» rilegge comunque il manifest, quindi una versione ancora più nuova non si perde.
   Prova rimasta: build 3 staging, che dopo la 2 dovrebbe risultare «programmata» con «Installa ora».
2. **Messaggio quando manca il file online: scritto** (`UpdateError.UNAVAILABLE`), stesso ramo. Prova rimasta: togliere `verifiche/aggiornamento/update.json` e toccare «Controlla ora».
3. **Ripristino un quadro alla volta: scritto** (`feature/ripristino-un-quadro`), `BackupManagerTest` 19 su 19.
4. **Foto guida: scritto** (`fix/foto-guida`, `overlaySession`), test unitari verdi. Regola: ultima allineata e non tagliata → tagliata tenuta → in attesa → niente. Mai una esclusa dal video. Se tutte sono escluse non compare nemmeno «Primo scatto».
5. **Suite completa sui punti 1-4**: avviata alle 2:45 circa sul codice dei punti 1-4: guardare l'esito in `verifiche/suite-0.txt` e `suite-1.txt` (servono «OK» in tutti e due), rifarla se manca. Nel giro precedente, sul solo punto 1-2: 135 su 136; l'unico fallito (`NavigationTest`, attesa di 5 s) da solo passa 3 volte su 3: era il carico. Attese dei test portate a 15 s.
6. **Numero di versione e «Novità» nell'avviso, prima di installare.** «È pronto l'aggiornamento 1.6.0» e un pulsante «Novità» che apre `NewsDialog`.
   Piano: campo facoltativo `changelog` in `update.json` (le app vecchie ignorano i campi sconosciuti), scritto da `scripts/manifest-aggiornamento.sh` da `CHANGELOG.md`, sotto i 64 KB di `MAX_MANIFEST_BYTES` (oggi sono 4 KB: tenere solo le ultime versioni, con un controllo nello script).
   `UpdateRecord`/`UpdateStore` ricordano `versionName` e testo; si leggono con `parseChangelog` + `unseenReleases(tutte, installata, versione del manifest)`. Senza il campo, niente pulsante. Un testo illeggibile non deve mai fermare l'aggiornamento.
   Il download resta automatico (feature 0): le novità si leggono prima di **installare**; quando manca il permesso, anche prima di scaricare. Da dire a Mirko: si vedrà dall'aggiornamento **successivo** a quello che contiene questa funzione.
7. **Aggiornamento pronto che «sparisce» senza rete.** Ipotesi, solo letta nel codice: con `SCHEDULED` o `READY_TO_INSTALL`, un controllo fallito per `NETWORK`/`UNAVAILABLE`/`TIMEOUT` sostituisce l'esito registrato (`recordFor` in `UpdateRules.kt`). Prima il test; se è vero, tenere l'esito «pronto».
8. **Snap «calamita»**: nuovo ramo `feature/snap`, piano in `docs/unita/18-snap/piano.md`. Se è più difficile del previsto, lasciarlo a metà con scritto a che punto è.
9. **Ricerca Google Drive**, solo documento (`docs/ricerche/google-drive.md`): permessi (solo i file creati dall'app), progetto Google Cloud, scadenza dell'accesso, se il selettore di cartelle accetta Drive. Fonti ufficiali. Nessun dato personale nelle ricerche.
10. **Progetto del backend per seguire un quadro**, solo documento (`docs/ricerche/backend-condivisione.md`): Laravel o Kotlin/KMP, dove ospitarlo e costi, invito senza account, quali foto inviare, confronto con una cartella Drive condivisa.
11. **Chiusura:** suite completa, lint, «In preparazione» in `CHANGELOG.md`, README delle unità, `docs/prove-prossima-versione.md`, unione dei rami 1-7 in `develop` e invio di `develop` (autorizzato). Poi spegnere ciò che è elencato sotto e **togliere il blocco**.

## Rami
Uno sopra l'altro, da `develop` (d9ba203): `feature/aggiornamento-pronto` → `feature/ripristino-un-quadro` → `fix/foto-guida`. `develop` ha un commit non ancora inviato (backlog riordinato).

## Processi avviati da Claude, da chiudere alla fine
- **Blocco della sospensione:** `systemd-inhibit --who="Claude PaintLapse" … sleep 6h` (attività `byylrch4n`), scade da solo verso le 8:30. Si toglie fermando quell'attività o quel processo `sleep 6h`; verificare con `systemd-inhibit --list`.
- Emulatori 5554 e 5558 (`Samsung_Galaxy_A25 -read-only`: le modifiche non restano), 5560 (`PL_temp_agg`, AVD temporaneo creato da Claude in `~/.android/avd/`: si può cancellare). **Il 5556 è di Mirko: non toccarlo.**
- Server di prova: `scripts/pubblica-locale.sh stop` (con `ANDROID_SERIAL=emulator-5560`).

## Comandi
- Suite divisa sui due emulatori (circa 3-4 minuti): `bash /tmp/claude-1000/s/896458637886/scratchpad/suite2.sh`, esiti in `verifiche/suite-0.txt` e `suite-1.txt`. Se lo script non c'è più: compilare, installare i due APK, `am instrument -e numShards 2 -e shardIndex 0|1`.
- Prova dell'aggiornamento: `scripts/pubblica-locale.sh N` con `ANDROID_SERIAL=emulator-5560` (server su 127.0.0.1:8000).
- Mai `adb uninstall` né `pm clear`, nemmeno dentro uno script (`reinstalla-staging.sh` disinstalla: non usarlo).
