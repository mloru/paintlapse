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
