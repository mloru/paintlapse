# PaintLapse

App Android che trasforma un quadro *paint by numbers* in un timelapse: una foto a ogni sessione di pittura, e a fine quadro un video della
tela che si riempie di colore.

È un progetto personale, fatto per una sola persona: niente store, niente account, niente pubblicità, niente statistiche.
**Foto e dati restano sul telefono**; l'app usa la rete solo per cercare e scaricare i propri aggiornamenti.

## Cosa fa
- **Scatto guidato:** la foto precedente appare in trasparenza sull'anteprima, per ritrovare la stessa inquadratura.
- **Allineamento automatico:** riconosce la tela, la raddrizza, la sovrappone alle foto precedenti e uniforma la luce. Le foto originali non vengono
  mai modificate.
- **Foto da rifare:** se la tela è tagliata o la foto non si allinea, lo dice subito e propone di rifarla.
- **Foto in verticale o in orizzontale:** il quadro si vede sempre dritto; se serve, si gira con un tocco.
- **Video:** stop-motion o dissolvenza, da guardare, salvare nella galleria o condividere. A scelta, la data su ogni foto.
- **Scheda del quadro:** prima e dopo, date, link del kit, colori principali e una cartolina da condividere.
- **Backup e ripristino:** uno zip per quadro in una cartella del telefono scelta da chi usa l'app, sempre aggiornato.
- **Aggiornamenti:** l'app si aggiorna da sola dalle [release](https://github.com/mloru/paintlapse/releases) di questo repository, dopo aver verificato
  l'impronta SHA-256 del file.

## Requisiti
Android 16 (API 36) o successivo, processore arm64, fotocamera posteriore. Interfaccia in italiano.

## Installazione
Si scarica l'APK dall'[ultima release](https://github.com/mloru/paintlapse/releases/latest) e si installa con `adb install -r paintlapse-<versione>.apk`.
Al primo aggiornamento Android chiede il permesso «Installa app sconosciute»; sui Samsung va disattivato «Blocco automatico».

**Disinstallando l'app si perdono quadri e foto**, a meno di aver scelto prima una cartella in ⋮ → «Backup/ripristino»: da lì si recupera tutto.

## Compilare
Servono JDK, Android SDK e `ANDROID_HOME` impostata.

```
scripts/verifica.sh              # build debug, lint, test unitari
scripts/emulatore.sh             # avvia l'emulatore
scripts/prove-allineamento.sh    # copia sull'emulatore le foto di prova, che non sono nel repository
```

I test strumentati **svuotano il database dell'app**: solo su emulatore o dispositivi di sviluppo. La build di release richiede una chiave di firma, che non
è nel repository: senza, l'APK esce non firmato.

## Com'è fatta
Kotlin, Jetpack Compose, CameraX, Room, WorkManager, OpenCV per le immagini, MediaCodec per il video. Il codice è in
`app/src/main/java/it/mirkolorusso/paintlapse/`:

| Cartella | Contenuto |
|---|---|
| `camera/`, `photo/` | scatto, blocco di esposizione e bianco, salvataggio |
| `align/` | riconoscimento della tela, allineamento, luce |
| `video/` | montaggio e codifica del timelapse |
| `card/` | colori del quadro e cartolina |
| `backup/` | copia di sicurezza e ripristino |
| `update/`, `news/` | aggiornamento automatico e novità di ogni versione |
| `data/` | database |
| `ui/`, `navigation/` | schermate |

## Documentazione
- [Changelog](CHANGELOG.md): cosa cambia in ogni versione
- [Specifiche e vincoli](CLAUDE.md)
- [Stato dei lavori](docs/BACKLOG.md) e [metodo di lavoro](docs/processo.md)
- [Una scheda per ogni parte](docs/unita/), con le scelte fatte e come rivederle, pensata per chi viene da PHP
- [Script](scripts/README.md)
