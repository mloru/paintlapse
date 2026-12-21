# Firma dell'APK, keystore e aggiornamenti

## Perché si firma
Android installa solo APK firmati. La firma dice "questo APK viene dallo stesso autore del
precedente": è l'**unica** cosa che permette a un'app di aggiornare se stessa o di essere
aggiornata. Paragone approssimativo: la chiave SSH del deploy, ma legata all'identità dell'app per sempre.

Regola: stesso `applicationId` + stessa chiave = aggiornamento; chiave diversa = Android
rifiuta (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). L'unica via è disinstallare, e così **si perdono
tutti i dati** dell'app (foto e quadri). Per questo, in PaintLapse, `applicationId` e chiave
di release sono definitivi e la chiave va salvata in backup.

## Keystore, alias, password
- **Keystore** (`.jks`, qui formato PKCS12): un file cifrato che contiene una o più chiavi.
  Il nostro: `~/keystores/paintlapse-release.jks`, fuori dal repository.
- **Alias**: il nome della chiave dentro il keystore (`paintlapse`). Un keystore può averne più d'una.
- **Due password**: del keystore (`storePassword`) e della chiave (`keyPassword`). Qui sono uguali.
- Certificato: coppia RSA 4096 bit, valida 100 anni, `CN=PaintLapse`, autofirmata (non serve
  nessuna autorità: nessuno store la controlla).
- **Impronta (fingerprint) SHA-256**: l'hash del certificato. È pubblica, serve a riconoscere
  la chiave (e un giorno a verificare che un APK è "dei nostri").

## keystore.properties
File locale, ignorato da git (come `.env`), letto da `app/build.gradle.kts`. Contiene percorso,
alias e password. Se manca, la debug compila lo stesso e la release esce *non firmata*
con un avviso (e quindi non installabile): meglio che firmare per errore con la chiave debug. L'avviso compare solo quando Gradle
riconfigura (anche con `assembleDebug`), non quando riusa la configuration cache.

## Schemi di firma v1/v2/v3
La firma ha versioni. v1 firma i singoli file nello zip (vecchia), **v2** firma l'APK intero
(Android 7+), **v3** aggiunge la rotazione delle chiavi (Android 9+). Con minSdk 36 AGP
usa v2 e basta, e va bene. v3 serve solo *quando* si ruota la chiave, e si può introdurre
allora (firmando il nuovo APK con una *lineage*): oggi basta conservare la chiave attuale.

## Strumenti
- `keytool` (nel JDK): crea e ispeziona i keystore.
- `apksigner verify --verbose --print-certs app-release.apk` (nei build-tools): verifica la
  firma di un APK e mostra l'impronta; deve coincidere con quella del certificato.
- `adb install -r`: installa **sopra** la versione esistente mantenendo i dati. Se la firma
  è diversa fallisce; senza `-r` fallisce se il pacchetto esiste già.

## Firma e aggiornamento automatico (unità 04)
`PackageInstaller` accetta un aggiornamento solo se è firmato con gli stessi certificati dell'app installata. L'app lo
controlla **prima** di installare (`ApkInspector`: SHA-256 di `signingInfo.apkContentsSigners` dell'APK scaricato contro
quelli installati), così una firma diversa dà un errore nostro (`APK_INVALID`). Provato con un APK ri-firmato con una
chiave usa e getta (`pubblica-locale.sh N --firma-diversa`). Se la chiave cambiasse, nessun aggiornamento sarebbe più possibile.
