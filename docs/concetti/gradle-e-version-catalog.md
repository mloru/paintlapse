# Gradle, AGP, version catalog e Compose BOM

## Gradle = Composer + make + runner dei test
Gradle è il build tool: risolve le dipendenze (come Composer), compila, esegue test e produce
l'APK (cosa che in PHP non esiste: non c'è un "pacchetto da installare" da costruire).
- `./gradlew` è il *wrapper*: scarica la versione di Gradle fissata in
  `gradle/wrapper/gradle-wrapper.properties`. Come se il repo includesse la propria versione di Composer.
- **AGP** (Android Gradle Plugin) è il plugin che insegna a Gradle cos'è un'app Android
  (manifest, risorse, dex, firma). Gradle sta ad AGP come Laravel sta a un suo pacchetto.
- I task si lanciano per nome: `./gradlew assembleDebug` ≈ `composer run build`.
  Task usati qui: `assembleDebug`, `assembleRelease`, `lint` (analisi statica, tipo phpstan),
  `testDebugUnitTest` (phpunit sulla JVM, senza telefono). `assembleRelease` a mano fallisce se `updateManifestUrl` è vuoto
  (una release che non si aggiorna mai): per un controllo di sviluppo si aggiunge `-PconsentiUrlVuoto`.

## File di build
| File | Equivalente |
|---|---|
| `settings.gradle.kts` | elenco dei moduli e dei repository (`composer.json` → `repositories`) |
| `build.gradle.kts` (root) | configurazione comune, qui quasi vuoto |
| `app/build.gradle.kts` | il modulo `app`: `require`, `autoload`, config di build |
| `gradle/libs.versions.toml` | *version catalog*: tutte le versioni in un posto solo |

`.kts` = script Kotlin: il file di build è codice vero, non JSON. Più potente di `composer.json`
(qui ci legge `keystore.properties`), ma anche più facile da rendere illeggibile.

## Version catalog
`libs.versions.toml` ha tre sezioni: `[versions]` (numeri), `[libraries]` (coordinate
`gruppo:nome` + versione), `[plugins]`. Nel build si scrive `implementation(libs.androidx.core.ktx)`:
Gradle genera l'accessor `libs.…` dai nomi (trattini e punti diventano punti).
È come avere le versioni di tutti i pacchetti in un unico file invece che sparse.

## Compose BOM
Compose è composto da decine di librerie (`ui`, `material3`, `foundation`…) che devono avere versioni
compatibili tra loro. Il **BOM** (*Bill of Materials*) è un pacchetto "meta" che fissa la versione di
ognuna: si dichiara `platform(libs.androidx.compose.bom)` e poi le librerie Compose **senza versione**.
Paragone: un metapacchetto Composer con `require` tutti pinnati, tipo i componenti Symfony che salgono
insieme di versione.

## compileSdk, targetSdk, minSdk
- `compileSdk`: contro quale versione dell'API Android compila il codice (come "PHP di sviluppo").
- `targetSdk`: per quale versione dichiari di aver testato il comportamento.
- `minSdk`: versione minima su cui l'app si installa (qui 36).
Alcune librerie nuove **pretendono** un `compileSdk` minimo: per esempio Compose 1.13
(BOM 2026.11+) richiede 37.1.

### Minor release dell'SDK (37.0 contro 37.1)
Da Android 16 le API hanno anche una release "minore" (37.0, 37.1) senza cambiare il numero maggiore
(37): le piattaforme si installano separate (`platforms/android-37.1`). In AGP 9 si scrive
`compileSdk { version = release(37) { minorApiLevel = 1 } }`. `targetSdk` resta intero (37).
Paragone PHP: come compilare contro 8.4 invece di 8.3 per usare funzioni nuove, senza cambiare il
runtime minimo richiesto.
