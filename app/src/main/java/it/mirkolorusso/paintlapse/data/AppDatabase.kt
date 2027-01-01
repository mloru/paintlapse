package it.mirkolorusso.paintlapse.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Database dell'app. REGOLE per i dati di lei (mai perderli negli aggiornamenti):
 * - mai `fallbackToDestructiveMigration*`: una migrazione mancante deve far crashare, non cancellare;
 * - ogni cambio di schema = `version` + 1 e una migrazione; lo schema `N.json` già committato non si modifica;
 * - preferire `autoMigrations = [AutoMigration(from = 1, to = 2)]` (con `spec` per rinomine/cancellazioni);
 *   `Migration` scritta a mano solo se l'AutoMigration non basta. Vedi MigrationTest.
 */
@Database(
    entities = [Painting::class, Session::class],
    version = 5,
    exportSchema = true,
    // 1 → 2 (app 1.3.0): due colonne nuove in `session`, nessun dato toccato.
    // 2 → 3 (app 1.4.0): data di acquisto e link in `painting`, nessun dato toccato.
    // 3 → 4 (app 1.5.0): rotazione in `painting`, 0 per i quadri che c'erano già.
    // 4 → 5 (app 1.8.0): livelli delle correzioni in `session`, vuoti = come le altre foto.
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5)],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun paintingDao(): PaintingDao
    abstract fun sessionDao(): SessionDao

    companion object {
        const val DEFAULT_NAME = "paintlapse.db"

        /** Unico punto di configurazione, riusato anche dai test (con un altro [name]). */
        fun build(context: Context, name: String = DEFAULT_NAME): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, name).build()
    }
}
