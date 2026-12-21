# Unità 01 — revisione

Revisore: subagente nuovo (Opus, `medium`), 2026-12-21. Diff letto: `git diff develop...HEAD`.

## Esito: approvata con correzioni minori
Nessun problema bloccante o importante. Le correzioni sotto sono di precisione (codice di build e
documenti) e si possono fare prima del merge o in coda alla prossima unità.

## Verifiche rieseguite dal revisore
- `./gradlew assembleDebug assembleRelease lint testDebugUnitTest`: verde (lint: 0 errori, 12 avvisi
  già noti: versioni più nuove, risorse inutilizzate del wizard).
- Senza `keystore.properties` (spostato e poi rimesso): la configuration cache si invalida da sola
  ("file system entry 'keystore.properties' has been removed"), compare l'avviso, esce
  `app-release-unsigned.apk`. Con il file: cache invalidata di nuovo, APK firmato.
- `apksigner verify --verbose --print-certs`: v2 vero, v1/v3 falsi, `CN=PaintLapse`, RSA 4096,
  SHA-256 `5a1e1279…fc7620c`, uguale al README. R8 attivo (release 1,4 MB contro 48 MB della debug).
- Prova temporanea (ripristinata con `git checkout`): con `enableV2Signing = true` e
  `enableV3Signing = true` AGP produce **solo v3**. L'affermazione del README è vera.
- Compose 1.13.0 (`ui-android`, `aar-metadata.properties`): `minCompileSdk=37`, `minCompileMinorSdk=1`;
  sul PC c'è solo `platforms/android-37.0`, niente `cmdline-tools`. Su Google Maven dopo 2026.09.00
  vengono 2026.11.01 e 2026.12.00: 2026.09.00 è davvero l'ultimo BOM utilizzabile. Divergenza ben motivata.
- Segreti: nessun file `jks`/`keystore` tracciato; `.gitignore` copre `keystore.properties`, `*.jks`,
  `*.keystore`, `verifiche/`, `/app/release/`, `.gradle`. La password (46 caratteri, mai stampata)
  non compare in nessun file del repo, nella storia git né nei transcript. Permessi: `~/keystores` 700,
  `.jks` 600, `keystore.properties` 600. Il keystore non è stato toccato.
- Manifest: `allowBackup="false"`, `fullBackupContent` rimosso, `backup_rules.xml` eliminato.

## v2 contro v3 (punto 3 della richiesta)
Tenere v2 è corretto. La rotazione della chiave non richiede che l'APK di oggi sia v3: la si fa
quando serve, firmando il **nuovo** APK con v3/v3.1 e una *lineage* (`apksigner rotate`) firmata con
la chiave vecchia. Ciò che serve ora è solo conservare la chiave attuale, cosa già prevista.

## Problemi
1. **Minore — `docs/concetti/backup-android.md:13`.** "l'app dichiara di non voler essere salvata" è
   impreciso: da Android 12 `allowBackup="false"` disattiva il backup su cloud ma **non** il D2D
   (lo dice la documentazione ufficiale, sezione "Backup and restore" delle novità di Android 12).
   Così letto, contraddice il paragrafo D2D più sotto. Correzione: "disattiva il backup su cloud;
   il trasferimento tra dispositivi resta possibile". Di conseguenza in `README.md:39-40` sostituire
   "lo dice il piano" con il rimando alla documentazione ufficiale (resta vero che non è provato su Samsung).
2. **Minore — `docs/concetti/firma-apk.md:28-31`.** Manca il punto che rassicura: v3 serve solo
   *quando* si ruota la chiave, e si può introdurre allora (vedi sopra). Aggiungere una riga.
3. **Minore — `app/build.gradle.kts:10-13`.** `rootProject.file("keystore.properties")` è calcolato
   due volte. Più idiomatico: `val keystoreFile = rootProject.file(...)` e
   `val hasKeystore = keystoreFile.exists()`, riusato nel blocco `apply`.
4. **Minore — `app/build.gradle.kts:34`.** Se nel file manca `storeFile`, `getProperty` dà `null` e
   l'errore di Gradle è oscuro. Usare `requireNotNull(keystoreProperties.getProperty("storeFile")) {
   "storeFile mancante in keystore.properties" }` (idem per le altre tre chiavi, o una funzione locale).
5. **Minore — `app/build.gradle.kts:47`.** L'avviso viene stampato a ogni configurazione, anche per
   `assembleDebug`, e non ricompare quando la configuration cache è riusata. Accettabile; basta
   dirlo in `docs/concetti/firma-apk.md` ("l'avviso compare solo quando Gradle riconfigura").
6. **Minore — `docs/concetti/build-debug-release-r8.md:27`.** Non spiega `packageScope`: con
   `setOf("androidx.**", "kotlin.**", "kotlinx.**")` R8 sembra lavorare solo sulle librerie, non sul
   codice dell'app (`mapping.txt` non contiene `it.mirkolorusso.paintlapse`). Quindi
   l'offuscamento descritto sopra oggi non tocca il nostro codice. Verificarlo e scriverlo in una riga.
7. **Minore, fuori dal diff — `ui/theme/Theme.kt:44`.** Controllo `SDK_INT >= S` inutile con minSdk 36
   (lint `ObsoleteSdkInt`, CLAUDE.md: niente controlli di versione). È area di Mirko (Compose):
   segnalarlo a lui nell'unità 02, non correggerlo qui.
8. **Nota — working tree.** Durante la revisione Android Studio ha creato `.idea/inspectionProfiles/`
   (non tracciata, non del revisore). Decidere se versionarla o ignorarla.

## Vincoli di CLAUDE.md
Rispettati: nessun permesso aggiunto, nessun dato su cloud, `applicationId` invariato, firma di
release dal primo giorno, R8 attivo, nuove librerie rinviate alle unità che le usano. Documentazione
entro le lunghezze di `processo.md` (README 81 righe, concetti 23–43), con paragoni PHP pertinenti.

## Esito delle correzioni
1. Fatto: `backup-android.md` ora dice "disattiva il backup su cloud; D2D resta possibile"; README rimanda alla documentazione ufficiale Android 12.
2. Fatto: aggiunta in `firma-apk.md` la riga su v3 e rotazione (lineage).
3. Fatto: `keystoreFile`/`hasKeystore` calcolati una volta in `app/build.gradle.kts`.
4. Fatto: `keystoreProp()` con `requireNotNull` e messaggio chiaro per le 4 chiavi.
5. Fatto: `firma-apk.md` spiega che l'avviso compare solo quando Gradle riconfigura.
6. Fatto, config invariata: provato che `packageScope` esclude il codice dell'app da R8 (mapping 0 voci con, 8 senza); documentato in `build-debug-release-r8.md`. Non è un errore: decisione a Mirko se rimuoverlo.
7. Fatto: nota in `docs/BACKLOG.md` ("Note per le unità"), `Theme.kt` non toccato.
8. Fatto: `/.idea/inspectionProfiles` aggiunto a `.gitignore`.
