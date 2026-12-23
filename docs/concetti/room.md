# Room: entità, DAO, database

Room è l'ORM leggero di Android sopra SQLite. Paragone PHP: Eloquent/Doctrine, ma più esplicito e **verificato a compile time**:
una query SQL sbagliata non compila.

| Room | Laravel / Doctrine |
|---|---|
| `@Entity` (data class) | Model / Entity (con le colonne dichiarate qui, non in una migrazione) |
| `@Dao` (interfaccia con `@Query`, `@Insert`) | repository di query / query builder; qui scrivi SQL vero |
| `@Database` (classe astratta) | la connessione + l'elenco dei model |
| `Flow<List<T>>` da un `@Query` | un `watch` che riemette il risultato a ogni modifica della tabella (nessun equivalente in PHP classico) |

## Come lo usiamo (`data/`)
- `Painting` e `Session` sono entità; `Session` ha una chiave esterna verso `painting` con `ON DELETE CASCADE`
  (come `->constrained()->cascadeOnDelete()` in una migrazione Laravel) e un indice `(painting_id, taken_at)`.
- Nomi di tabella e colonna **espliciti** (`@ColumnInfo(name = "started_at")`): rinominare una proprietà Kotlin non cambia lo schema.
- `@Embedded(prefix = "corner_") CanvasCorners?`: una data class "appiattita" in 8 colonne; se tutte sono NULL l'oggetto è `null`.
- Le funzioni DAO `suspend` girano fuori dal thread principale da sole (Room sceglie il dispatcher); i `Flow` si osservano.
- `PaintingRepository` è l'unico punto che UI e worker usano; `db.withTransaction { }` = `DB::transaction()`.
- `Instant` ↔ `Long` e `PaintingStatus` ↔ stringa si spiegano con i `@TypeConverter` (`Converters.kt`): Room non sa da solo
  salvare tipi non primitivi. L'enum si salva col suo `code` ("IN_CORSO"), non col nome Kotlin: rinominare l'enum non rompe i dati.

## Test
Test strumentati con database **in memoria** (`Room.inMemoryDatabaseBuilder`): veloci, isolati, spariscono a fine test.
Paragone: SQLite `:memory:` nei test PHPUnit di Laravel. Girano sull'emulatore perché usano il vero SQLite di Android.
`runBlocking` e non `runTest`: Room lavora su thread veri, e il tempo virtuale di `runTest` farebbe scadere i timeout.

## Query di proiezione (unità 07)
Una `@Query` può restituire una data class che **non è un'entità**: Room abbina le colonne del risultato alle proprietà
per nome (`SELECT ... COUNT(s.id) AS sessionCount` → `PaintingOverview.sessionCount`). Paragone: un DTO riempito da una
`select` con `join` + `group by`, invece di un modello Eloquent con `withCount('sessions')`. Nessuna tabella nuova, quindi
nessuna migrazione e `1.json` invariato. Il `Flow` osserva **tutte** le tabelle della query: aggiungere una sessione fa
riemettere la lista.
