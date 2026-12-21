# Unità 01 — build, backup, firma di release

## Cosa e perché
Il progetto generato dal wizard di Android Studio diventa la base delle unità successive:
1. dipendenze all'ultima versione stabile compatibile (Compose, activity, lifecycle);
2. **backup su cloud Google disattivato**: le foto restano solo sul telefono (vincolo del progetto);
3. **firma di release** con la chiave definitiva. Se la chiave si perde o cambia, gli aggiornamenti
   automatici (feature 0) non funzionano più e l'utente perde i dati: va creata subito e messa al sicuro.

Nessun codice dell'app è cambiato: sono solo file di build, manifest e documenti.
Piano originale: [piano.md](piano.md).

## Come rivederla
```
git log --oneline develop..feature/01-build     # un commit per passo
git diff develop...feature/01-build -- . ':!docs'
```
Ordine di lettura:
1. `.gitignore`: il vecchio file aveva `keystore.propertiesverifiche/` su una riga sola, quindi
   nessuna delle due voci funzionava. Era un rischio concreto: il file con la password sarebbe finito in git.
2. `gradle/libs.versions.toml`: tre versioni salite; chiave `lifecycleRuntimeKtx` → `lifecycle`.
3. `app/src/main/AndroidManifest.xml` e `res/xml/data_extraction_rules.xml` (`backup_rules.xml` eliminato).
4. `app/build.gradle.kts`: lettura di `keystore.properties`, `signingConfigs`, `signingConfig` della release.
Nessun segreto è nel repo: `git ls-files | grep -E 'jks|keystore'` non deve stampare nulla.

## Verifiche (tutte eseguite)
| Verifica | Esito |
|---|---|
| `./gradlew assembleDebug assembleRelease lint testDebugUnitTest` | OK |
| Debug con `keystore.properties` rimosso | OK; la release esce non firmata, con avviso |
| `apksigner verify --print-certs` sulla release | verificato (schema v2), `CN=PaintLapse`, impronta uguale a quella sotto |
| `git status` | né `.jks` né `keystore.properties` visibili; `git check-ignore` conferma |
| Emulatore (API 36): `adb install -r` della release + `am start` | l'app parte ("Hello Android!"), nessun `AndroidRuntime` in logcat |
| `dumpsys package` | nessun `ALLOW_BACKUP` tra i flag |
| Debug installata, poi release con `-r` | `INSTALL_FAILED_UPDATE_INCOMPATIBLE`: la firma conta davvero |

Screenshot: `verifiche/01/release-avvio.png` (cartella ignorata da git, solo sul tuo disco).
**Non provato**: trasferimento tra dispositivi (D2D) reale e prove sul Pixel (non necessarie per questa unità).
Non verificato empiricamente nemmeno che `allowBackup="false"` lasci attivo il D2D;
ma lo dice la documentazione ufficiale di Android 12 (backup e ripristino); il comportamento può variare con il produttore; per questo c'è l'idea "esporta/importa" in BACKLOG.

## Impronta del certificato
SHA-256 (pubblica):
`5A:1E:12:79:82:01:F0:9B:6D:F8:8F:9C:55:EE:98:17:8E:E0:E3:FF:2C:34:B6:CA:05:22:40:92:9F:C7:62:0C`

Chiave: RSA 4096, PKCS12, alias `paintlapse`, `CN=PaintLapse`, valida dal 2026-12-21 al 2126-11-27.
Per controllarla: `keytool -J-Duser.language=en -list -v -keystore ~/keystores/paintlapse-release.jks -alias paintlapse`
(il `-J-Duser.language=en` serve perché con locale italiano keytool va in errore).

## Backup della chiave
**Da fare tu, prima di installare qualsiasi cosa sul telefono di lei.** Servono tre cose:
1. Il file `~/keystores/paintlapse-release.jks`, copiato su **almeno due supporti separati** (es. chiavetta + disco esterno).
2. La **password**: sta in `keystore.properties` nella root del progetto (chiavi `storePassword`,
   uguale a `keyPassword`). Salvala nel password manager. È stata generata casualmente e non è mai
   stata stampata né registrata altrove: se perdi sia questo file sia il manager, la chiave è inutilizzabile.
3. L'alias: `paintlapse`.
Senza file + password non si può firmare un aggiornamento compatibile: l'unico rimedio sarebbe una disinstallazione, con perdita dei dati.
Il `.jks` e `keystore.properties` non vanno mai in git né in cartelle sincronizzate col cloud non cifrate.

## Decisioni prese in autonomia
- **(Superata dall'unità 02b: ora compileSdk 37.1 e BOM 2026.12.00.)** BOM Compose 2026.09.00 invece di 2026.12.00 (divergenza dal piano).** Il BOM 2026.11.01 e 2026.12.00
  portano Compose 1.13, che pretende `compileSdk` ≥ 37.1; sul PC c'è solo 37.0 e non c'è `sdkmanager`.
  2026.09.00 (Compose 1.12.x) è l'ultimo provato che compila. Scartato: installare la piattaforma 37.1
  (modifica fuori dal repo, non ripetibile su un altro computer senza istruzioni). Si può ribaltare più
  avanti installando 37.1 e portando `compileSdk` a 37.1. Activity-compose 1.13.1 e lifecycle 2.11.1 vanno bene.
- **Schema di firma: resta quello scelto da AGP (v2).** Il piano parlava di "v2/v3"; l'APK ne ha uno solo.
  Provato `enableV3Signing = true`: AGP firma solo v3 (non entrambi). Scartato perché non dà vantaggi
  oggi (la rotazione delle chiavi non è prevista); v2 funziona su API 36.
- **`hasKeystore` letto a configurazione.** Se `keystore.properties` manca, avviso e release non firmata,
  come da piano.
- **Spiegazione D2D senza prova** (vedi sopra).

## Concetti (da leggere se Gradle/Android sono nuovi)
- [Gradle, AGP, version catalog, BOM, compileSdk](../../concetti/gradle-e-version-catalog.md)
- [Build type debug/release e R8](../../concetti/build-debug-release-r8.md)
- [Firma APK, keystore, alias, apksigner](../../concetti/firma-apk.md)
- [Auto Backup e D2D](../../concetti/backup-android.md)
- [applicationId e chiave definitivi](../../concetti/applicationid-e-chiave.md)

## Cosa resta per te
Backup della chiave (sopra) e revisione di questa unità. Aggiunto anche in BACKLOG, "Serve Mirko".
