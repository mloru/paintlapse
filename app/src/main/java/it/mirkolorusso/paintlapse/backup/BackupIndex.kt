package it.mirkolorusso.paintlapse.backup

import it.mirkolorusso.paintlapse.data.CanvasCorners
import it.mirkolorusso.paintlapse.data.Painting
import it.mirkolorusso.paintlapse.data.PaintingStatus
import it.mirkolorusso.paintlapse.data.PhotoCorrections
import it.mirkolorusso.paintlapse.data.Session
import it.mirkolorusso.paintlapse.photo.validRotation
import it.mirkolorusso.paintlapse.video.Corrections
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Versione del formato: cresce solo se un'app vecchia non saprebbe più leggere la copia. */
const val BACKUP_FORMAT = 1

/** Un quadro con le sue foto, come sta nel database. */
data class PaintingWithSessions(val painting: Painting, val sessions: List<Session>)

/**
 * L'indice dentro ogni zip della copia: uno zip, un quadro. Indipendente dalle tabelle: cambiare lo schema del database non rende illeggibili le copie vecchie.
 * I fotogrammi allineati non ci sono: si ricalcolano dalle foto originali.
 */
@Serializable
data class BackupIndex(
    val format: Int = BACKUP_FORMAT,
    /** Identifica l'installazione che scrive la copia: un'altra non deve mai sovrascriverla. */
    val backupId: String,
    val writtenAt: Long,
    val paintings: List<BackupPainting>,
    /** Nome dello zip di cui questo prende il posto: se si interrompe prima di cancellarlo, quello vecchio non conta più. */
    val replaces: String? = null,
) {
    val photoCount: Int get() = paintings.sumOf { it.photos.size }
}

@Serializable
data class BackupPainting(
    val title: String,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val status: String,
    /** Nome, tra [photos], della foto di riferimento. */
    val reference: String? = null,
    /** x e y dei quattro angoli, nell'ordine di [CanvasCorners]. */
    val corners: List<Double>? = null,
    val photos: List<BackupPhoto>,
    /** Giorni dal 1970. */
    val purchasedOn: Long? = null,
    val link: String? = null,
    val rotation: Int = 0,
)

@Serializable
data class BackupPhoto(
    val name: String,
    val size: Long,
    val takenAt: Long,
    val note: String? = null,
    val aeLocked: Boolean = false,
    val awbLocked: Boolean = false,
    val keepCut: Boolean = false,
    /** Livelli scelti solo per questa foto: ombre, colori, riflessi. */
    val corrections: List<Int>? = null,
)

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

fun BackupIndex.encode(): ByteArray = json.encodeToString(this).encodeToByteArray()

/** Null se il file è troncato, corrotto o scritto da un'app più nuova. */
fun decodeBackupIndex(bytes: ByteArray): BackupIndex? = try {
    json.decodeFromString<BackupIndex>(bytes.decodeToString()).takeIf { it.format <= BACKUP_FORMAT }
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

fun CanvasCorners.toList() = listOf(topLeftX, topLeftY, topRightX, topRightY, bottomRightX, bottomRightY, bottomLeftX, bottomLeftY)

private fun List<Double>.toCorners() = CanvasCorners(this[0], this[1], this[2], this[3], this[4], this[5], this[6], this[7])

fun PhotoCorrections.toList() = listOf(shadows, colors, glare)

fun BackupPhoto.toCorrections(): PhotoCorrections? =
    corrections?.takeIf { it.size == 3 }?.map { it.coerceIn(Corrections.RANGE) }?.let { PhotoCorrections(it[0], it[1], it[2]) }

/** Riga da inserire al ripristino: senza id e senza riferimento, che dipendono dal nuovo id del quadro. */
fun BackupPainting.toPainting() = Painting(
    title = title,
    startedAt = Instant.ofEpochMilli(startedAt),
    finishedAt = finishedAt?.let(Instant::ofEpochMilli),
    status = PaintingStatus.entries.firstOrNull { it.code == status } ?: PaintingStatus.IN_PROGRESS,
    corners = corners?.takeIf { it.size == 8 }?.toCorners(),
    purchasedOn = purchasedOn?.let(LocalDate::ofEpochDay),
    link = link,
    rotation = validRotation(rotation),
)
