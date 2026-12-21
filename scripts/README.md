# scripts/

Script per agenti: output minimo (una riga se va bene, solo le righe utili se fallisce).
Funzionano da qualunque cartella. SDK in `/opt/android-sdk`. Le uscite vanno in `verifiche/` (fuori da git).

| Script | Uso | Cosa fa |
|---|---|---|
| `emulatore.sh [stop]` | `scripts/emulatore.sh` | Avvia l'AVD Samsung_Galaxy_A25 (senza finestra) se non c'è, attende il boot, sblocca. `stop` lo spegne. |
| `verifica.sh [task...]` | `scripts/verifica.sh assembleDebug` | Gradle (default: assembleDebug lint testDebugUnitTest). Log in `verifiche/gradle-ultimo.log`. Anche con esito OK stampa gli avvisi `w:` del compilatore Kotlin (conteggio + max 20). Errore se `connected*AndroidTest` esegue 0 test; prima di un `connected*AndroidTest` disinstalla l'app se quella installata non è debuggable (release). |
| `installa.sh debug\|release\|staging [--senza-avvio]` | `scripts/installa.sh debug` | Installa l'APK già compilato, avvia l'app (salvo `--senza-avvio`), segnala crash. Solo su emulatore o dispositivi di sviluppo. Se la firma cambia o il versionCode scende (solo emulatore) disinstalla (dati persi). |
| `manifest-aggiornamento.sh [--sha HEX] [--version-code N] <apk> <apkUrl> [note]` | `scripts/manifest-aggiornamento.sh app.apk app-2.apk` | Stampa il manifest JSON (versionCode/versionName da `aapt2`, sha256 dal file). Le opzioni falsificano i valori per le prove negative. Base anche per il rilascio reale. |
| `pubblica-locale.sh N [--solo-build\|--sha-errato\|--firma-diversa\|--code-manifest M]` / `stop` | `scripts/pubblica-locale.sh 2` | Compila staging con versionCode N, copia in `verifiche/aggiornamento/`, scrive `update.json`, serve su 127.0.0.1:8000 con `adb reverse`. `stop` ferma server e reverse (sempre, a fine lavoro). |
| `reinstalla-staging.sh [N] [allow\|default\|ignore]` | `scripts/reinstalla-staging.sh 1` | Riporta l'emulatore allo stato «appena installata con adb»: compila staging con versionCode N (default 1), force-stop, installa senza avviare, imposta l'appop `REQUEST_INSTALL_PACKAGES` (default `allow`; `default` = permesso non concesso), stampa la versione. |
| `prova-aggiornamento.sh N [NN] [secondi]` | `scripts/prova-aggiornamento.sh 2` | Pubblica la build N (`pubblica-locale.sh`), riavvia l'app dal launcher, attende (default 8 s), screenshot in `verifiche/NN/aggiornamento-N.png` (NN default `05`), stampa testi UI, log `PaintLapseUpdate` e versione. Il server resta attivo: a fine lavoro `pubblica-locale.sh stop`. |
| `versione-app.sh` | `scripts/versione-app.sh` | Una riga: versionCode, versionName, installer e appop `REQUEST_INSTALL_PACKAGES` dell'app installata. |
| `controlla-aggiornamento.sh [secondi]` | `scripts/controlla-aggiornamento.sh 8` | Dall'app: ⋮ → «Aggiornamenti» → «Controlla ora»; attende e stampa i testi della schermata (esito), il log `PaintLapseUpdate` e la versione installata. Non conferma il dialogo del sistema (usa `tocca.sh "Update"`). |
| `worker-aggiornamento.sh stato\|esegui [secondi]` | `scripts/worker-aggiornamento.sh stato` | `stato`: job periodico dell'app in jobscheduler (vincoli richiesti e non soddisfatti; vuoto = nessun job). `esegui` (solo staging): lancia il worker una volta con gli stessi vincoli e backoff 10 s (WorkManager non lascia anticipare il job periodico), stampa il log `PaintLapseUpdate` e la versione. |
| `rete.sh consumo\|normale\|stato` | `scripts/rete.sh consumo` | Solo emulatore: `consumo` spegne il wifi (resta la rete cellulare, a consumo), `normale` lo riaccende (da fare a fine lavoro), `stato` stampa rete predefinita e se è a consumo. |
| `screenshot.sh NN nome` | `scripts/screenshot.sh 02 lista` | Salva `verifiche/02/lista.png`. |
| `ui.sh` | `scripts/ui.sh` | Elenca `testo \| content-desc \| bounds` dei nodi UI, per `adb shell input tap X Y`. |
| `tocca.sh "testo"` | `scripts/tocca.sh "Nuovo quadro"` | Tap al centro del nodo con quel testo/content-desc (esatto, poi parziale). Errore se non trovato. |
| `scrivi.sh "testo"` | `scripts/scrivi.sh "Quadro di Anna"` | Scrive nel campo col fuoco (`input text`): spazi → `%s`, apostrofi e simboli della shell protetti. Solo ASCII: con accenti, `%` o caratteri di controllo si ferma (exit 3). |
| `ruota.sh 0\|1` | `scripts/ruota.sh 1` | Disattiva la rotazione automatica e imposta `user_rotation` (0 verticale, 1 orizzontale). |
| `riavvia-processo.sh` | `scripts/riavvia-processo.sh` | HOME, `am kill` ripetuto finché `pidof` è vuoto (timeout ~10 s, errore se resta vivo), stampa i PID, riavvia l'app. |
| `permesso.sh grant\|revoke\|reset\|fisso\|stato [PERM]` | `scripts/permesso.sh reset` | Permesso runtime dell'app (default CAMERA). `reset` = revoke + azzera i flag (come mai chiesto); `fisso` = revoke + user-fixed (come "negato per sempre"); `stato` = riga di dumpsys. Stampa sempre lo stato finale; errore se l'app non dichiara il permesso. |
| `fotocamera.sh [libera\|uso]` | `scripts/fotocamera.sh libera` | `libera` oppure `in uso: <pacchetto>`, dal log eventi di `dumpsys media.camera` (ultimo CONNECT/DISCONNECT per dispositivo). Con l'argomento attende fino a 8 s lo stato richiesto (exit 1 altrimenti): dopo HOME la camera si libera con 2-3 s di ritardo. |
| `controlla-dex.sh [apk]` | `scripts/controlla-dex.sh` | Con dexdump cerca classi con superclasse package-private in altro pacchetto (default APK release). Output `dex OK` o le violazioni. Usa `controlla-dex.py`. |
| `ciclo-camera.sh` | `scripts/ciclo-camera.sh` | Con la schermata di scatto aperta: rotazione 1/0, HOME, ritorno dal launcher, morte del processo + riavvio, BACK; una riga OK/FAIL per passo (stato camera, stessa schermata, una sola MainActivity). |
| `controlla-schema.sh` | `scripts/controlla-schema.sh` | Schemi Room `app/schemas/**/N.json`: errore se uno già committato è modificato (working tree) o se nella storia di HEAD un commit ne ha modificato/cancellato uno o la cartella è sparita dopo essere stata committata, avviso se nuovo e non tracciato, errore se la versione di `@Database` non ha il suo json. `verifica.sh` lo lancia prima **e dopo** Gradle (KSP riscrive in silenzio gli schemi). |
| `foto.sh [NN]` | `scripts/foto.sh 08` | Solo lettura, solo build debug (`run-as`) e solo su emulatore o dispositivi di sviluppo. Elenca `files/paintings/**` e `cache/scatti/` con i byte, segnala i `.tmp` rimasti (exit 1), copia la foto più recente in `verifiche/NN/ultima.jpg` e stampa dimensioni, formato ed EXIF orientation (`python3 -I` + Pillow). |
| `chiudi-unita.sh <branch>` | `scripts/chiudi-unita.sh feature/02-x` | Merge `--no-ff` del branch in `develop` (working tree pulita richiesta). Non tocca il backlog. |

`_comune.sh` è incluso dagli altri script (root del repo, PATH di adb ed emulator) e fornisce:
- **Scelta del dispositivo:** con più dispositivi collegati gli script usano l'emulatore (`ANDROID_SERIAL`); se non c'è, si fermano.
- **`solo_emulatore "operazione"`:** da chiamare prima di ogni `uninstall`/`pm clear`. Su un dispositivo che non è un emulatore (serial `emulator-*` o `ro.kernel.qemu=1`) esce con errore (exit 3) e spiega cosa fare a mano. Usata da `verifica.sh` e `installa.sh`. (`permesso.sh` revoca solo permessi runtime, non cancella dati.)
- **`solo_dispositivi_sviluppo "operazione"`:** da chiamare prima di ogni operazione che installa o modifica lo stato dell'app o del dispositivo. Consentita solo su emulatore o su un dispositivo il cui seriale (`adb devices`) è in `scripts/dispositivi-sviluppo.txt` (file locale, nel `.gitignore`; una riga per seriale, `#` = commento; modello in `dispositivi-sviluppo.txt.esempio`). Altrimenti esce con errore (exit 4) e spiega come aggiungere il Pixel. Usata da `installa.sh`, `permesso.sh` (tranne `stato`), `reinstalla-staging.sh`, `prova-aggiornamento.sh`, `riavvia-processo.sh`, `ruota.sh`, `foto.sh`, `scrivi.sh`, `controlla-aggiornamento.sh`, `pubblica-locale.sh` (senza `--solo-build`) e `verifica.sh` (solo per i `connected*AndroidTest`). Mai aggiungere il seriale del Samsung di lei.
- **`avvia_app`:** `am start -W` con MAIN/LAUNCHER, per non creare una seconda `MainActivity` (usata da `installa.sh` e `riavvia-processo.sh`).

Esempio di ciclo:
```
scripts/emulatore.sh && scripts/verifica.sh assembleDebug && scripts/installa.sh debug && scripts/ui.sh
```
