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
}
