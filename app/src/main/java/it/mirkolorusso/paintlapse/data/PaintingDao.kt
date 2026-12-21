package it.mirkolorusso.paintlapse.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * ATTENZIONE: mai `@Insert(onConflict = REPLACE)` su `Painting`: REPLACE è DELETE + INSERT e la CASCADE
 * di `Session` cancellerebbe tutte le sessioni del quadro. Per modificare usare `@Update` o `@Upsert`.
 * Il futuro `deletePainting` deve anche cancellare `filesDir/paintings/<id>/` (dopo la transazione),
 * perché la CASCADE toglie le righe ma non i file.
 */
@Dao
interface PaintingDao {
    @Insert
    suspend fun insert(painting: Painting): Long

    /** Lista osservata: in corso prima, poi dal più recente. Il Flow riemette a ogni modifica della tabella. */
    @Query("SELECT * FROM painting ORDER BY (status = 'IN_CORSO') DESC, started_at DESC")
    fun observeAll(): Flow<List<Painting>>

    @Query("SELECT * FROM painting WHERE id = :id")
    fun observeById(id: Long): Flow<Painting?>

    @Query("SELECT * FROM painting WHERE id = :id")
    suspend fun getById(id: Long): Painting?

    @Query("UPDATE painting SET reference_photo_path = :path WHERE id = :id")
    suspend fun setReferencePhoto(id: Long, path: String)

    /** Stato e data insieme, in un solo UPDATE: restano sempre coerenti. Su un quadro già finito non fa nulla. */
    @Query("UPDATE painting SET status = 'FINITO', finished_at = :finishedAt WHERE id = :id AND status = 'IN_CORSO'")
    suspend fun finish(id: Long, finishedAt: Instant)
}
