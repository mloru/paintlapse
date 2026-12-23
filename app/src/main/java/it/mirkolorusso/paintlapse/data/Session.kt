package it.mirkolorusso.paintlapse.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

/** Una sessione di pittura = uno scatto. Cancellando il quadro si cancellano le sue sessioni (CASCADE). */
@Entity(
    tableName = "session",
    foreignKeys = [
        ForeignKey(
            entity = Painting::class,
            parentColumns = ["id"],
            childColumns = ["painting_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["painting_id", "taken_at"])],
)
data class Session(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "painting_id") val paintingId: Long,
    @ColumnInfo(name = "taken_at") val takenAt: Instant,
    /** Path relativi a `filesDir`. */
    @ColumnInfo(name = "original_path") val originalPath: String,
    @ColumnInfo(name = "aligned_path") val alignedPath: String? = null,
    @ColumnInfo(name = "alignment_score") val alignmentScore: Double? = null,
    val note: String? = null,
    /** Esposizione e bilanciamento del bianco bloccati allo scatto (registrati per diagnosticare l'A25). */
    @ColumnInfo(name = "ae_locked") val aeLocked: Boolean,
    @ColumnInfo(name = "awb_locked") val awbLocked: Boolean,
)

/** Serve la normalizzazione della luce (pipeline, punto 4) se non si sono bloccati entrambi. */
val Session.needsLightNormalization: Boolean get() = !(aeLocked && awbLocked)
