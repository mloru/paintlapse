# kotlinx.serialization, data class e data object

- `data class Camera(val paintingId: Long)`: classe con `equals`, `hashCode`, `toString`, `copy`
  generati. Paragone: un DTO immutabile.
- `data object PaintingList`: singleton con gli stessi benefici (`toString` leggibile, `equals`).
- `@Serializable`: il **plugin del compilatore** (`kotlin-serialization`, stessa versione di Kotlin)
  genera il codice di (de)serializzazione a compile time, senza reflection; con R8 le regole keep necessarie arrivano con le librerie (verificato in release). Paragone:
  `JsonSerializable` / i normalizer di Symfony, ma generati.
- Serve a Navigation 3 per salvare il back stack nel `Bundle` e ripristinarlo.

Nel progetto: plugin nei `build.gradle.kts` e `kotlinx-serialization-core` 1.9.0 nel version catalog
(la 1.10+ richiede stdlib 2.3, più recente del nostro Kotlin 2.2.10).

## `Json` per il manifest di aggiornamento (unità 04)
`kotlinx-serialization-json` 1.9.0 (stessa `version.ref` del core) legge `update.json` in una `@Serializable data class
UpdateManifest`. `Json { ignoreUnknownKeys = true }` ignora i campi futuri (le build già installate non si rompono);
i campi senza default (`versionCode`, `apkUrl`, …) sono obbligatori e un JSON incompleto lancia `SerializationException`,
che `parseManifest` trasforma in `MANIFEST_INVALID`. Paragone: `json_decode` + un DTO validato. Con R8 le regole arrivano
con la libreria (provato sullo staging minificato).
