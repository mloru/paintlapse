# Unità 02b — compileSdk 37.1 + Compose BOM più recente

## Obiettivo
Mirko ha installato la piattaforma `android-37.1`. Si toglie il ripiego dell'unità 01: BOM Compose
2026.09.00 al posto della più recente, perché Compose 1.13 richiede compileSdk 37.1.

## Decisioni
- `compileSdk` a 37.1, con la sintassi AGP 9 per le minor release: verificarla nella documentazione AGP.
  `targetSdk` resta 37.
- BOM Compose all'ultima stabile (2026.12.00 al 2026-12-21; ricontrollare). Altre librerie solo se il
  nuovo BOM lo richiede.
- Se 37.1 o il nuovo BOM creano problemi non risolvibili in modo pulito, si torna indietro e si
  documenta il motivo.

## Passi
1. `compileSdk` 37.1 → `scripts/verifica.sh`.
2. BOM → `scripts/verifica.sh`, `scripts/verifica.sh connectedDebugAndroidTest`.
3. Release: `scripts/verifica.sh assembleRelease`, `scripts/controlla-dex.sh`, `scripts/installa.sh release`,
   percorso lista → segnaposto → ruota → riavvia-processo → BACK.
4. Documenti:
   - README dell'unità, breve;
   - correggere la decisione sul BOM in `docs/unita/01-build/README.md` (con una nota "superata dall'unità 02b");
   - spiegare le minor release dell'SDK (37.0 contro 37.1) nel concetto già esistente su Gradle/SDK.

## Rischi
API deprecate o cambi di comportamento di Compose 1.13 (avvisi di lint).
