package it.mirkolorusso.paintlapse.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate

/** Un quadro. Nomi di tabella e colonne espliciti: rinominare la proprietà Kotlin non cambia lo schema. */
@Entity(tableName = "painting")
data class Painting(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    @ColumnInfo(name = "started_at") val startedAt: Instant,
    @ColumnInfo(name = "finished_at") val finishedAt: Instant? = null,
    val status: PaintingStatus = PaintingStatus.IN_PROGRESS,
    /** Path relativo a `filesDir`. Null finché non c'è il primo scatto (la tela vuota). */
    @ColumnInfo(name = "reference_photo_path") val referencePhotoPath: String? = null,
    /** Giorno in cui ha comprato il kit, se lo ha scritto. */
    @ColumnInfo(name = "purchased_on") val purchasedOn: LocalDate? = null,
    /** Pagina del kit sul sito del produttore, se l'ha aggiunta. */
    val link: String? = null,
    /** Gradi in senso orario di cui girare foto e video per vederli dritti: 0, 90, 180 o 270. Vedi `photo/Rotation.kt`. */
    @ColumnInfo(defaultValue = "0") val rotation: Int = 0,
    /** Null finché la tela non è stata riconosciuta (feature 2). */
    @Embedded(prefix = "corner_") val corners: CanvasCorners? = null,
)
