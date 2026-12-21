# Build type debug/release e R8

## Due varianti dello stesso codice
Android compila l'app in "build type":
- **debug**: veloce, simboli di debug, firmata con una chiave di debug generata da Android Studio
  (diversa su ogni computer). È quello che si installa durante lo sviluppo.
- **release**: ottimizzata, minimizzata, firmata con la tua chiave. È quella che arriva sul telefono di lei.

Paragone: `APP_ENV=local APP_DEBUG=true` contro `production` con `config:cache` e
`composer install --no-dev -o`. Stesso codice, due artefatti diversi.

APK prodotti in `app/build/outputs/apk/{debug,release}/`.

## R8: minificatore e ottimizzatore
In release gira **R8**, che fa tre cose sul bytecode:
1. *shrinking*: toglie le classi e i metodi mai usati (tree shaking — come togliere dal `vendor/`
   tutto ciò che non viene mai chiamato);
2. *obfuscation*: rinomina classi e metodi in nomi corti (`a.b.c`);
3. *optimization*: inlining e altre ottimizzazioni.

Effetto collaterale: ciò che viene usato solo via **reflection** (stringhe che nominano classi,
come le facade o il container Laravel) R8 non lo vede e lo cancella. Si risolve con regole *keep*
in `proguard-rules.pro`. Per questo la release va sempre provata davvero, non solo compilata:
un crash può comparire solo lì. Regola del progetto: se R8 rompe qualcosa, si aggiunge una regola
mirata, **non** lo si disattiva.

In `app/build.gradle.kts` il blocco `optimization { enable = true; packageScope = … }`
è la configurazione di R8 di AGP 9.

**Attenzione a `packageScope`**: limita R8 ai pacchetti elencati (qui solo `androidx`, `kotlin`,
`kotlinx`). Verificato togliendolo: senza, `mapping.txt` contiene 8 voci `it.mirkolorusso…` (codice
dell'app trattato da R8); con, zero. Quindi oggi shrinking e offuscamento **non toccano il codice
dell'app**, solo le librerie. Va bene finché l'app è piccola; se si vuole proteggere anche il nostro
codice, basta togliere `packageScope` (poi riprovare la release, per le regole keep).

## DEX
Il codice Kotlin/Java diventa bytecode `.class`, poi `.dex` (formato di Android), poi finisce
nell'APK (uno zip con dex, risorse, manifest). R8 produce direttamente il dex.

## Come provarla
`adb install -r app/build/outputs/apk/release/app-release.apk`, poi `adb shell am start -n
it.mirkolorusso.paintlapse/.MainActivity` e `adb logcat -d | grep AndroidRuntime`:
se non c'è nessuna riga, nessun crash di runtime.

## Caso reale: `IllegalAccessError` su `CollectionsKt__*` (unità 02)
Con `packageScope` che include `kotlin.**`, aggiungendo kotlinx.serialization la release crashava
all'avvio: R8 spostava una classe-parte delle facade Kotlin (`CollectionsKt__MutableCollectionsJVMKt`)
in un altro pacchetto rispetto alla superclasse. Soluzione mirata in `keepRules/rules.keep`:
`-keepnames class kotlin.collections.**Kt__** { *; }`. Il debug non lo mostra: la release va provata.
