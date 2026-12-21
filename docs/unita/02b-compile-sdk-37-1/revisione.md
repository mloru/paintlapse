# Revisione unità 02b — compileSdk 37.1 e BOM Compose 2026.12.00

**Esito: approvata con correzioni** (nessun problema bloccante).

Verificato: `scripts/verifica.sh` OK (assembleDebug, lint, unit test). Sintassi AGP 9
`release(37) { minorApiLevel = 1 }` corretta e accettata dalla build; `targetSdk` resta 37.
Lint: 0 errori, 12 avvisi tutti preesistenti (versioni più nuove, risorse inutilizzate, label
ridondante), nessuno legato a Compose 1.13. Test strumentati ed emulatore non rieseguiti (nessun
cambio funzionale).

## Problemi
1. **Importante** — `app/src/main/java/it/mirkolorusso/paintlapse/ui/paintings/PaintingListScreen.kt:32`:
   con il nuovo BOM il compilatore Kotlin segnala `ListItem(headlineContent = …)` deprecato ("usa
   l'overload con `content` come lambda finale"). Su `develop` (BOM 2026.09.00) lo stesso file compila
   senza avvisi: la deprecazione arriva da questa unità. Il piano la indicava come rischio, ma il
   README (`docs/unita/02b-compile-sdk-37-1/README.md:26`) non la nomina, perché `verifica.sh` lancia
   Gradle con `-q` e nasconde gli avvisi `w:`. Correzione: citarla nel README; la modifica al codice
   spetta a Mirko (area Compose), meglio come voce nel BACKLOG o subito, prima dell'unità 03.
2. **Minore** — `docs/concetti/gradle-e-version-catalog.md:42-43`: la frase è spezzata ("è il motivo per
   cui in questa unità / Compose 1.13 … richiede compileSdk 37.1"). Correzione: "Alcune librerie nuove
   **pretendono** un `compileSdk` minimo: per esempio Compose 1.13 (BOM 2026.11+) richiede 37.1."
3. **Minore** — `docs/unita/01-build/README.md:61`: grassetto rotto, `**` di troppo dopo "(divergenza dal
   piano)." Correzione: togliere il `**` finale o chiudere il primo grassetto dopo "2026.12.00".

## Fuori dal diff
- `scripts/verifica.sh:10`: con `-q` gli avvisi del compilatore Kotlin (`w:`) non arrivano nemmeno nel
  log (verificato). Suggerito: togliere `-q` (il log è già su file) e stampare in coda le righe `^w: `,
  così le deprecazioni emergono da sole. Nota: se la compilazione viene dalla cache, gli avvisi non
  si ripetono.

## Esito delle correzioni
1. Corretto: `ListItem` passa a `ListItem(onClick, supportingContent) { Text(titolo) }`; nessun avviso `w:`; test strumentato OK (1) e lista verificata sull'emulatore (`verifiche/02b/lista.png`); deprecazione citata nel README.
2. Corretto: frase riscritta in `docs/concetti/gradle-e-version-catalog.md`.
3. Corretto: grassetto rotto in `docs/unita/01-build/README.md`.
