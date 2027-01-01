package it.mirkolorusso.paintlapse.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    /** Se `painting_id` non esiste lancia SQLiteConstraintException (chiave esterna). */
    @Insert
    suspend fun insert(session: Session): Long

    @Query("SELECT * FROM session WHERE painting_id = :paintingId ORDER BY taken_at, id")
    fun observeByPainting(paintingId: Long): Flow<List<Session>>

    @Query("SELECT * FROM session WHERE painting_id = :paintingId ORDER BY taken_at DESC, id DESC LIMIT 1")
    suspend fun getLast(paintingId: Long): Session?

    @Query("SELECT * FROM session WHERE painting_id = :paintingId ORDER BY taken_at, id")
    suspend fun getByPainting(paintingId: Long): List<Session>

    @Query("SELECT * FROM session WHERE id = :id")
    fun observeById(id: Long): Flow<Session?>

    @Query("SELECT * FROM session WHERE id = :id")
    suspend fun getById(id: Long): Session?

    @Query("DELETE FROM session WHERE id = :id")
    suspend fun delete(id: Long)

    /** Quadri con almeno uno scatto mai elaborato. */
    @Query("SELECT DISTINCT painting_id FROM session WHERE aligned_path IS NULL AND alignment_score IS NULL ORDER BY painting_id")
    suspend fun paintingsWithPending(): List<Long>

    @Query("UPDATE session SET aligned_path = :path, alignment_score = :score, visible_share = :visibleShare WHERE id = :id")
    suspend fun setAlignment(id: Long, path: String?, score: Double?, visibleShare: Double?)

    /** Rimette in attesa la foto, stavolta con il permesso di completarla. */
    @Query("UPDATE session SET keep_cut = 1, aligned_path = NULL, alignment_score = NULL, visible_share = NULL WHERE id = :id")
    suspend fun keepCut(id: Long)

    /** Tutti e tre i livelli, o tutti null = come le altre. */
    @Query("UPDATE session SET correction_shadows = :shadows, correction_colors = :colors, correction_glare = :glare WHERE id = :id")
    suspend fun setCorrections(id: Long, shadows: Int?, colors: Int?, glare: Int?)

    @Query("UPDATE session SET correction_shadows = NULL, correction_colors = NULL, correction_glare = NULL WHERE painting_id = :paintingId")
    suspend fun resetCorrections(paintingId: Long)

    /** Rimette tutto in attesa: con bordi diversi i fotogrammi di prima non valgono più. */
    @Query("UPDATE session SET aligned_path = NULL, alignment_score = NULL, visible_share = NULL WHERE painting_id = :paintingId")
    suspend fun resetAlignment(paintingId: Long)
}
