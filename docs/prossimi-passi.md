# Prossimi passi (per Mirko)

Riepilogo del 27 dicembre 2026, in ordine di priorità. L'elenco completo è in [BACKLOG.md](BACKLOG.md), sezione «Serve Mirko».
Online c'è la 1.6.0. In `develop`, non pubblicate: ombra tolta anche dalle ultime foto e colori simili fra giorno e sera.

## 1. Backup della chiave (se non l'hai già completato)
Senza quella chiave non si può più aggiornare l'app sul telefono di lei.
- Seconda copia di `~/keystores/paintlapse-release.jks` fuori da Drive: chiavetta o password manager.
- Password (`storePassword` in `keystore.properties`) e alias `paintlapse` nel password manager; poi togli `keystore.properties` da Drive.
- Per verificare una copia, `sha256sum` deve dare `ba23c723154aa40a22e3ac57a7f20337a4e95945b56af2119e3342c31545b5bb`.
- Salva anche `~/paintlapse-rilasci/`: contiene i `mapping.txt`, senza i quali gli errori della release non si leggono.

## 2. Sul telefono di lei
Le prove sono in [prove-prossima-versione.md](prove-prossima-versione.md), parte 3. Le più importanti:
- «Aggiornamenti» dice 1.6.0, e quadri e foto ci sono ancora;
- scegliere con lei la cartella della copia di sicurezza;
- Blocco automatico: se è acceso, gli aggiornamenti si fermano (l'app lo segnala). Decidere se lasciarlo spento.

**Solo `adb install -r` con un APK di `rilasci/`.** Mai Android Studio, mai `adb uninstall`, mai «Cancella dati».

## 3. Prima della prossima versione
Stesso file, parte 1: foto di giorno e di sera dalla sua postazione, e una seduta con pittura scura nuova nell'ultima foto. Poi basta dire «pubblica».

## 4. Da provare quando hai tempo
- **Snap a calamita:** è pronto nel ramo `feature/snap` e aspetta una prova sul Pixel.
- **Google Drive:** vedere se il selettore di «Backup/ripristino» sul Pixel lo offre ([ricerca](ricerche/google-drive.md)).

## 5. Senza urgenza
- Rivedere le unità dai README in `docs/unita/`. Le ultime sono dalla 22 alla 25, sul video.
- Decidere se fare «Seguire un quadro» ([progetto](ricerche/backend-condivisione.md)).
