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
in `app/src/main/keepRules/rules.keep`. Per questo la release va sempre provata davvero, non solo compilata:
un crash può comparire solo lì. Regola del progetto: se R8 rompe qualcosa, si aggiunge una regola
mirata, **non** lo si disattiva.

In `app/build.gradle.kts` il blocco `optimization { enable = true }` è la configurazione di R8 di AGP 9,
senza `packageScope`: R8 tratta **tutto**, codice dell'app compreso (rinomina anche le nostre classi).

**Perché niente `packageScope`**: limitando R8 a certi pacchetti si attiva la compilazione *parziale*,
dove R8 può spostare una classe e lasciare la sua superclasse package-private in un altro pacchetto:
crash `IllegalAccessError` a runtime, magari solo su un percorso poco usato. La configurazione standard
(senza scope) è la più collaudata.

**`mapping.txt`**: con l'offuscamento serve per leggere gli stack trace. Va **conservato per ogni
versione rilasciata** (`app/build/outputs/mapping/release/`), fuori dal repo pubblico dei rilasci.
Decisione ribaltabile da Mirko: rimettere `packageScope` richiede però `scripts/controlla-dex.sh` a ogni
release e regole keep allargate (`kotlin.**Kt__**`, `kotlinx.**Kt__**`), comunque incomplete.

## DEX
Il codice Kotlin/Java diventa bytecode `.class`, poi `.dex` (formato di Android), poi finisce
nell'APK (uno zip con dex, risorse, manifest). R8 produce direttamente il dex.

## Come provarla
`adb install -r app/build/outputs/apk/release/app-release.apk`, poi `adb shell am start -n
it.mirkolorusso.paintlapse/.MainActivity` e `adb logcat -d | grep AndroidRuntime`:
se non c'è nessuna riga, nessun crash di runtime.

## Caso reale: `IllegalAccessError` su `CollectionsKt__*` (unità 02)
Con `packageScope` (compilazione parziale) la release crashava all'avvio: R8 spostava
`CollectionsKt__MutableCollectionsJVMKt` in un altro pacchetto rispetto alla superclasse package-private.
Una regola keep curava solo il sintomo; la causa era `packageScope`, tolto. Il debug non lo mostra: la
release va provata, e `scripts/controlla-dex.sh` lo rileva staticamente su tutto il dex.

## `staging` (unità 04)
Terzo build type, copia della release con URL di prova e attività di debug: vedi [build-type-staging.md](build-type-staging.md).
Prova su codice minificato: parsing JSON e `PackageInstaller` funzionano con R8 attivo senza regole keep aggiuntive.
