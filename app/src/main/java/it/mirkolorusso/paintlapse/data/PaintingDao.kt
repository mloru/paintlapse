package it.mirkolorusso.paintlapse.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/**
 * ATTENZIONE: mai `@Insert(onConflict = REPLACE)` su `Painting`: REPLACE è DELETE + INSERT e la CASCADE
 * di `Session` cancellerebbe tutte le sessioni del quadro. Per modificare usare `@Update` o `@Upsert`.
 * [delete] toglie solo le righe (le sessioni per CASCADE): ai file pensa `PaintingRepository.deletePainting`.
 */
@Dao
interface PaintingDao {
    @Insert
    suspend fun insert(painting: Painting): Long

    /** Lista osservata: in corso prima, poi dal più recente. Il Flow riemette a ogni modifica della tabella. */
    @Query("SELECT * FROM painting ORDER BY (status = 'IN_CORSO') DESC, started_at DESC")
    fun observeAll(): Flow<List<Painting>>

    /**
     * Lista con il conteggio delle sessioni (LEFT JOIN: un quadro senza sessioni dà 0). Stesso ordinamento di [observeAll].
     * Room osserva entrambe le tabelle: aggiungere una sessione fa riemettere la lista.
     */
    @Query(
        """
        SELECT p.id AS id, p.title AS title, p.started_at AS startedAt, p.status AS status, COUNT(s.id) AS sessionCount
        FROM painting p LEFT JOIN session s ON s.painting_id = p.id
        GROUP BY p.id
        ORDER BY (p.status = 'IN_CORSO') DESC, p.started_at DESC
        """,
    )
    fun observeOverviews(): Flow<List<PaintingOverview>>

    @Query("SELECT * FROM painting ORDER BY id")
    suspend fun getAll(): List<Painting>

    @Query("SELECT * FROM painting WHERE id = :id")
    fun observeById(id: Long): Flow<Painting?>

    @Query("SELECT * FROM painting WHERE id = :id")
    suspend fun getById(id: Long): Painting?

    @Query("UPDATE painting SET reference_photo_path = :path WHERE id = :id")
    suspend fun setReferencePhoto(id: Long, path: String)

    /** Nuovo riferimento senza bordi noti: vanno cercati di nuovo. */
    @Query(
        """
        UPDATE painting SET reference_photo_path = :path,
            corner_tl_x = NULL, corner_tl_y = NULL, corner_tr_x = NULL, corner_tr_y = NULL,
            corner_br_x = NULL, corner_br_y = NULL, corner_bl_x = NULL, corner_bl_y = NULL
        WHERE id = :id
        """,
    )
    suspend fun resetCanvas(id: Long, path: String?)

    /** Riferimento e bordi insieme: i bordi valgono solo per quella foto. */
    @Query(
        """
        UPDATE painting SET reference_photo_path = :path,
            corner_tl_x = :tlX, corner_tl_y = :tlY, corner_tr_x = :trX, corner_tr_y = :trY,
            corner_br_x = :brX, corner_br_y = :brY, corner_bl_x = :blX, corner_bl_y = :blY
        WHERE id = :id
        """,
    )
    suspend fun setCanvas(
        id: Long, path: String,
        tlX: Double, tlY: Double, trX: Double, trY: Double, brX: Double, brY: Double, blX: Double, blY: Double,
    )

    /** Stato e data insieme, in un solo UPDATE: restano sempre coerenti. Su un quadro già finito non fa nulla. */
    @Query("UPDATE painting SET status = 'FINITO', finished_at = :finishedAt WHERE id = :id AND status = 'IN_CORSO'")
    suspend fun finish(id: Long, finishedAt: Instant)

    @Query("UPDATE painting SET status = 'IN_CORSO', finished_at = NULL WHERE id = :id")
    suspend fun reopen(id: Long)

    /** Un quarto di giro in senso orario. */
    @Query("UPDATE painting SET rotation = (rotation + 90) % 360 WHERE id = :id")
    suspend fun rotate(id: Long)

    /** Solo se non c'è ancora nessuna foto: dopo decide lei. */
    @Query("UPDATE painting SET rotation = :degrees WHERE id = :id AND reference_photo_path IS NULL")
    suspend fun setInitialRotation(id: Long, degrees: Int)

    @Query("UPDATE painting SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query(
        """
        UPDATE painting SET started_at = :startedAt, purchased_on = :purchasedOn, link = :link,
            finished_at = CASE WHEN status = 'FINITO' THEN COALESCE(:finishedAt, finished_at) ELSE NULL END
        WHERE id = :id
        """,
    )
    suspend fun updateDetails(id: Long, startedAt: Instant, finishedAt: Instant?, purchasedOn: LocalDate?, link: String?)

    @Query("DELETE FROM painting WHERE id = :id")
    suspend fun delete(id: Long)
}
