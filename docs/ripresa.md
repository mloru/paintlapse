# Ripresa: lavoro della notte del 26/12/2026

File provvisorio: si aggiorna alla fine di ogni punto e si cancella a lavoro finito. Dopo una compattazione si riparte **da qui**, senza rileggere la conversazione.

## Ordini di Mirko (26/12, prima di dormire)
- Fare **tutta la lista** qui sotto, da solo, senza aspettare risposte. **Non pubblicare niente**: niente tag, niente release. I punti 1-7 vanno in `develop`, lo snap resta nel suo ramo.
- **Alla fine togliere il blocco della sospensione** (vedi «Processi»): il coperchio è chiuso e il PC deve sospendersi.
- TDD: test rosso, correzione, verde; suite completa a fine blocco. Bug del punto 7 solo se il test lo conferma.
- Dopo ogni punto: commit, aggiornare questo file e il backlog (una voce finita passa da «Da fare» a «Fatto»).

## Lista
1-7. **Fatti e provati** (`feature/novita-prima`, sopra gli altri rami). Suite completa 144 su 144 alle 2:57. Provati davvero sul 5560: build 3 «programmata» con «Installa ora»;
   build 4 con nome, «Novità», 404 e rete assente senza perdere l'aggiornamento pronto, poi installata. Il punto 7 era un bug vero: confermato dal test rosso.
   Da dire a Mirko: le novità prima di installare si vedranno dall'aggiornamento **successivo** a quello che contiene questa funzione.
   Changelog, README, prove e backlog aggiornati, lint a posto.
8. **IN CORSO** (`feature/snap`, portato su `develop` dopo l'unione di 1-7, 9 e 10). **Snap «calamita»**: nuovo ramo `feature/snap`, piano in `docs/unita/18-snap/piano.md`. Se è più difficile del previsto, lasciarlo a metà con scritto a che punto è.
9. **FATTO** (`chore/ricerche`). **Ricerca Google Drive**, solo documento (`docs/ricerche/google-drive.md`): permessi (solo i file creati dall'app), progetto Google Cloud, scadenza dell'accesso, se il selettore di cartelle accetta Drive. Fonti ufficiali. Nessun dato personale nelle ricerche.
10. **FATTO** (`chore/ricerche`). **Progetto del backend per seguire un quadro**, solo documento (`docs/ricerche/backend-condivisione.md`): Laravel o Kotlin/KMP, dove ospitarlo e costi, invito senza account, quali foto inviare, confronto con una cartella Drive condivisa.
11. **Chiusura:** suite completa, lint, «In preparazione» in `CHANGELOG.md`, README delle unità, `docs/prove-prossima-versione.md`, unione dei rami 1-7 in `develop` e invio di `develop` (autorizzato). Poi spegnere ciò che è elencato sotto e **togliere il blocco**.

## Rami
Uno sopra l'altro, da `develop` (d9ba203): `feature/aggiornamento-pronto` → `feature/ripristino-un-quadro` → `fix/foto-guida` → `feature/novita-prima`. `develop` ha un commit non ancora inviato (backlog riordinato).

## Processi avviati da Claude, da chiudere alla fine
- **Blocco della sospensione:** `systemd-inhibit --who="Claude PaintLapse" … sleep 6h` (attività `byylrch4n`), scade da solo verso le 8:30. Si toglie fermando quell'attività o quel processo `sleep 6h`; verificare con `systemd-inhibit --list`.
- Emulatori 5554 e 5558 (`Samsung_Galaxy_A25 -read-only`: le modifiche non restano), 5560 (`PL_temp_agg`, AVD temporaneo creato da Claude in `~/.android/avd/`: si può cancellare). **Il 5556 è di Mirko: non toccarlo.**
- Server di prova: `scripts/pubblica-locale.sh stop` (con `ANDROID_SERIAL=emulator-5560`).

## Comandi
- Suite divisa sui due emulatori (circa 3-4 minuti): `bash /tmp/claude-1000/s/896458637886/scratchpad/suite2.sh`, esiti in `verifiche/suite-0.txt` e `suite-1.txt`. Se lo script non c'è più: compilare, installare i due APK, `am instrument -e numShards 2 -e shardIndex 0|1`.
- Prova dell'aggiornamento: `scripts/pubblica-locale.sh N` con `ANDROID_SERIAL=emulator-5560` (server su 127.0.0.1:8000).
- Mai `adb uninstall` né `pm clear`, nemmeno dentro uno script (`reinstalla-staging.sh` disinstalla: non usarlo).
