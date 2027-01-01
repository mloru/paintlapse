package it.mirkolorusso.paintlapse.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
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
    /** Quota di tela inquadrata (0..1), solo se la foto è esclusa perché ne manca un pezzo che si potrebbe completare. */
    @ColumnInfo(name = "visible_share") val visibleShare: Double? = null,
    /** «Tienila così»: entra nel video anche se tagliata, completata con la foto precedente. Lo decide solo lei. */
    @ColumnInfo(name = "keep_cut", defaultValue = "0") val keepCut: Boolean = false,
    /** Livelli scelti per questa foto nel video; null = come le altre. */
    @Embedded(prefix = "correction_") val corrections: PhotoCorrections? = null,
)

/**
 * Stato dell'allineamento, ricavato dalle due colonne: nessuna delle due = ancora da fare; il file = riuscito;
 * solo lo score = provato ma non riuscito.
 */
enum class AlignmentStatus { PENDING, ALIGNED, FAILED }

val Session.alignmentStatus: AlignmentStatus
    get() = when {
        alignedPath != null -> AlignmentStatus.ALIGNED
        alignmentScore != null -> AlignmentStatus.FAILED
        else -> AlignmentStatus.PENDING
    }

/** Esclusa solo perché manca un pezzetto di tela: può decidere di tenerla. */
val Session.canKeepCut: Boolean get() = alignmentStatus == AlignmentStatus.FAILED && visibleShare != null

val Session.isPending: Boolean get() = alignmentStatus == AlignmentStatus.PENDING

/** Serve la normalizzazione della luce (pipeline, punto 4) se non si sono bloccati entrambi. */
val Session.needsLightNormalization: Boolean get() = !(aeLocked && awbLocked)
