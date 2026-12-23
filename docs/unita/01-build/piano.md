# Unità 01 — build: dipendenze aggiornate, backup cloud disattivato, firma di release

## Obiettivo
Il progetto del wizard diventa una base pronta per le unità successive: dipendenze esistenti alle
ultime versioni stabili, niente backup su cloud Google, release firmata con la chiave definitiva.
Devono compilare la debug (anche senza keystore) e la release con R8, e la release firmata deve
partire sull'emulatore.

## Decisioni
- **Versioni** (stabili, verificate il 2026-12-21): Compose BOM 2026.02.01 → **2026.12.00**;
  activity-compose 1.8.0 → **1.13.1**; lifecycle-runtime-ktx 2.6.1 → **2.11.1**. Invariate perché già
  all'ultima stabile: AGP 9.5.3, core-ktx 1.20.0, junit 4.13.2, androidx.test.ext:junit 1.3.0,
  espresso 3.7.0. Nel toml la chiave `lifecycleRuntimeKtx` diventa `lifecycle`, per riusarla con
  gli altri artefatti lifecycle.
- **Kotlin resta 2.2.10**, cioè la versione di KGP portata da AGP 9.5.3; il plugin compose deve
  coincidere. Scartato: forzare KGP 2.5.0, oggi non serve.
- **Gradle resta 9.6.0**. Scartato: 9.9.4, perché non porta benefici.
- **Le nuove librerie arrivano nelle unità che le usano** (Nav3, serialization, CameraX, Room,
  WorkManager). Scartato: dichiararle tutte subito.
- **Backup: niente cloud, trasferimento tra dispositivi (D2D) consentito.**
  - Nel manifest: `allowBackup="false"`, e si rimuove `fullBackupContent`.
  - `data_extraction_rules.xml`: `<cloud-backup>` con `<exclude>` esplicito su tutti i domini.
    Un `<cloud-backup>` vuoto vorrebbe dire "tutto". `<device-transfer>` resta predefinito.
  - Si elimina `backup_rules.xml`, che vale solo per API ≤30.
  - Il D2D non è un piano di migrazione: annotare in BACKLOG l'idea futura "esporta/importa archivio".
- **Firma:**
  - `signingConfigs.release` legge `keystore.properties` dalla root, se esiste.
  - Se il file manca, la release esce non firmata con un avviso.
  - Scartato: firmare con la chiave debug quando manca il keystore, perché romperebbe gli aggiornamenti.
- **Keystore:**
  - Formato e chiave: PKCS12, RSA 4096, alias `paintlapse`, validità 36500 giorni, `CN=PaintLapse`.
  - Percorso: `~/keystores/paintlapse-release.jks`, con la cartella a 700 e il file a 600.
  - In `keystore.properties` il percorso è assoluto.

## Passi (uno per commit)
1. **`.gitignore`:** l'ultima riga è `keystore.propertiesverifiche/`, quindi nessuna delle due voci
   è ignorata. Separarle; aggiungere `*.keystore` e `/app/release/`. Verificare con
   `git check-ignore -v keystore.properties verifiche/x`. Fare questo commit PRIMA di creare segreti.
2. **Dipendenze:** aggiornare `libs.versions.toml`, poi `./gradlew assembleDebug`.
3. **Backup:** manifest e `data_extraction_rules.xml`; rimuovere `backup_rules.xml`.
4. **Firma in `app/build.gradle.kts`:**
   - `java.util.Properties`, lettura di `rootProject.file("keystore.properties")`;
   - `signingConfigs.create("release")` e `signingConfig` della release solo se il file esiste;
   - il blocco `optimization` resta com'è.
5. **Keystore (fuori dal repo, nessun commit):**
   - La password si genera e passa via ambiente, senza mai stamparla:
     `PL_KS_PASS=$(openssl rand -base64 36 | tr -d '/+=')`, poi
     `keytool -genkeypair -v -storetype PKCS12 -keystore ~/keystores/paintlapse-release.jks -alias paintlapse -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=PaintLapse" -storepass:env PL_KS_PASS -keypass:env PL_KS_PASS`
     (keytool: `/opt/android-studio/jbr/bin/keytool`).
   - Nello stesso comando scrivere `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`,
     `keyPassword`) con `chmod 600`.
   - Registrare l'impronta SHA-256 del certificato, che è pubblica.
6. **Documentazione:**
   - README dell'unità, con l'impronta e la sezione "Backup della chiave";
   - concetti in `docs/concetti/`;
   - voce in "Serve Mirko".

## Verifica
- `./gradlew assembleDebug assembleRelease lint testDebugUnitTest`: tutto verde.
- Con `keystore.properties` rinominato temporaneamente, `assembleDebug` passa.
- `apksigner verify --verbose --print-certs` sull'APK release: v2/v3 verificati, `CN=PaintLapse`,
  impronta uguale a quella registrata.
- `git status`: né `.jks` né `keystore.properties` visibili.
- Emulatore: `adb uninstall`, poi `adb install -r app-release.apk` e `am start`. Screenshot in
  `verifiche/01/`; in logcat nessun `AndroidRuntime`.
- `dumpsys package`: `ALLOW_BACKUP` assente.

## Rischi
- **Perdere la chiave o la password** significa niente più aggiornamenti: serve un backup subito.
- **La password non deve mai comparire in output**, né in log né in transcript.
- **R8:** se va in crash, aggiungere regole keep mirate; non disattivarlo mai.
- **Compose 1.13 con Kotlin 2.2.10:** se risultano incompatibili, rivalutare KGP e motivarlo nel README.

## Backup per Mirko
- Il file `.jks`, su almeno due supporti separati.
- La password, nel password manager.
- L'alias `paintlapse`.

## Concetti per il README
Gradle/AGP (contro Composer) · version catalog · Compose BOM · build type debug/release · R8 ·
firma APK, keystore, alias, v2/v3 · applicationId e chiave definitivi · Auto Backup e D2D ·
`adb install -r` e conflitto di firma · apksigner.
