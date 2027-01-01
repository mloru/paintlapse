package it.mirkolorusso.paintlapse.data

import androidx.room.withTransaction
import it.mirkolorusso.paintlapse.backup.BackupPainting
import it.mirkolorusso.paintlapse.backup.BackupPhoto
import it.mirkolorusso.paintlapse.backup.PaintingWithSessions
import it.mirkolorusso.paintlapse.backup.toCorrections
import it.mirkolorusso.paintlapse.backup.toPainting
import it.mirkolorusso.paintlapse.photo.ShotFiles
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/**
 * Unico punto di accesso ai dati per il resto dell'app (UI e worker non toccano i DAO).
 * [clock] iniettabile: nei test il tempo è deciso dal test.
 */
class PaintingRepository(
    private val db: AppDatabase,
    private val clock: Clock = Clock.systemUTC(),
    /** Riceve i path relativi dei file non più usati, da cancellare dal disco. */
    private val onFilesDiscarded: (List<String>) -> Unit = {},
    /** Il quadro non esiste più: va cancellata tutta la sua cartella. */
    private val onPaintingDeleted: (Long) -> Unit = {},
) {
    private val paintings = db.paintingDao()
    private val sessions = db.sessionDao()

    fun observePaintings(): Flow<List<Painting>> = paintings.observeAll()

    /** Righe della lista (quadro + numero di sessioni), sempre aggiornate. */
    fun observeOverviews(): Flow<List<PaintingOverview>> = paintings.observeOverviews()

    fun observePainting(id: Long): Flow<Painting?> = paintings.observeById(id)

    fun observeSessions(paintingId: Long): Flow<List<Session>> = sessions.observeByPainting(paintingId)

    suspend fun getPainting(id: Long): Painting? = paintings.getById(id)

    suspend fun lastSession(paintingId: Long): Session? = sessions.getLast(paintingId)

    /** Crea un quadro in corso e ne restituisce l'id. */
    suspend fun createPainting(title: String): Long =
        paintings.insert(Painting(title = title, startedAt = Instant.now(clock)))

    /**
     * Registra una sessione. Se il quadro non ha ancora la foto di riferimento, questa sessione
     * (il primo scatto = tela vuota) diventa il riferimento. Tutto in una transazione.
     * [takenAt]: momento dello scatto; se manca vale «adesso». Chi salva una foto lo passa, così la data
     * del record e quella nel nome del file coincidono.
     */
    suspend fun addSession(
        paintingId: Long,
        originalPath: String,
        aeLocked: Boolean,
        awbLocked: Boolean,
        alignedPath: String? = null,
        alignmentScore: Double? = null,
        note: String? = null,
        takenAt: Instant = Instant.now(clock),
    ): Long = db.withTransaction {
        val id = sessions.insert(
            Session(
                paintingId = paintingId,
                takenAt = takenAt,
                originalPath = originalPath,
                alignedPath = alignedPath,
                alignmentScore = alignmentScore,
                note = note,
                aeLocked = aeLocked,
                awbLocked = awbLocked,
            ),
        )
        if (paintings.getById(paintingId)?.referencePhotoPath == null) {
            paintings.setReferencePhoto(paintingId, originalPath)
        }
        id
    }

    suspend fun getSessions(paintingId: Long): List<Session> = sessions.getByPainting(paintingId)

    fun observeSession(id: Long): Flow<Session?> = sessions.observeById(id)

    /** Quadri con scatti ancora da allineare. */
    suspend fun paintingsToAlign(): List<Long> = sessions.paintingsWithPending()

    /**
     * Imposta foto di riferimento e bordi della tela, e rimette in attesa tutti gli scatti del quadro.
     * I vecchi fotogrammi si cancellano solo dopo la transazione: se fallisce, restano validi.
     */
    suspend fun setCanvas(paintingId: Long, referencePath: String, c: CanvasCorners) {
        val old = db.withTransaction {
            val all = sessions.getByPainting(paintingId)
            // Foto eliminata mentre se ne cercavano i bordi: non può più fare da riferimento.
            if (all.none { it.originalPath == referencePath }) return@withTransaction emptyList()
            val frames = all.mapNotNull { it.alignedPath }
            paintings.setCanvas(
                paintingId, referencePath,
                c.topLeftX, c.topLeftY, c.topRightX, c.topRightY, c.bottomRightX, c.bottomRightY, c.bottomLeftX, c.bottomLeftY,
            )
            sessions.resetAlignment(paintingId)
            frames
        }
        onFilesDiscarded(old)
    }

    /**
     * Elimina per sempre una foto, con il suo fotogramma. Se era il riferimento lo diventa la prima rimasta: bordi e
     * allineamento si rifanno da capo, quindi dopo va richiesto l'allineamento.
     */
    suspend fun deleteSession(id: Long) {
        val discarded = db.withTransaction {
            val session = sessions.getById(id) ?: return@withTransaction emptyList()
            sessions.delete(id)
            val files = listOfNotNull(session.originalPath, session.alignedPath)
            if (paintings.getById(session.paintingId)?.referencePhotoPath != session.originalPath) return@withTransaction files
            val left = sessions.getByPainting(session.paintingId)
            paintings.resetCanvas(session.paintingId, left.firstOrNull()?.originalPath)
            sessions.resetAlignment(session.paintingId)
            files + left.mapNotNull { it.alignedPath }
        }
        onFilesDiscarded(discarded)
    }

    /** Registra un fotogramma, ma solo se la foto esiste ancora e i bordi sono quelli usati per calcolarlo. False = da buttare. */
    suspend fun setAligned(session: Session, corners: CanvasCorners, path: String, score: Double): Boolean = db.withTransaction {
        if (paintings.getById(session.paintingId)?.corners != corners) return@withTransaction false
        if (sessions.getById(session.id) == null) return@withTransaction false
        sessions.setAlignment(session.id, path, score, visibleShare = null)
        true
    }

    /** Provato e non riuscito: non si riprova finché non cambiano i bordi. */
    suspend fun markNotAligned(sessionId: Long, score: Double) = sessions.setAlignment(sessionId, null, score, visibleShare = null)

    /** Allineabile, ma manca un pezzo di tela: fuori dal video finché lei non dice di tenerla. */
    suspend fun markCut(sessionId: Long, score: Double, visibleShare: Double) = sessions.setAlignment(sessionId, null, score, visibleShare)

    /** «Tienila così». Dopo va richiesto l'allineamento. */
    suspend fun keepCut(sessionId: Long) = sessions.keepCut(sessionId)

    /** Livelli delle correzioni per una foto sola; null = come le altre. */
    suspend fun setCorrections(sessionId: Long, c: PhotoCorrections?) = sessions.setCorrections(sessionId, c?.shadows, c?.colors, c?.glare)

    /** Tutte le foto del quadro seguono di nuovo i livelli generali. */
    suspend fun resetCorrections(paintingId: Long) = sessions.resetCorrections(paintingId)

    suspend fun finishPainting(id: Long) = paintings.finish(id, Instant.now(clock))

    /** Tutti i dati in un istante solo, per la copia di sicurezza. */
    suspend fun snapshot(): List<PaintingWithSessions> = db.withTransaction {
        paintings.getAll().map { PaintingWithSessions(it, sessions.getByPainting(it.id)) }
    }

    /**
     * Inserisce un quadro di una copia, tutto o niente. [place] mette al suo posto il file di una foto: se fallisce si annulla tutto.
     * Se manca la foto di riferimento lo diventa la prima rimasta, senza bordi.
     */
    suspend fun restore(saved: BackupPainting, photos: List<BackupPhoto>, place: (photo: BackupPhoto, path: String) -> Unit) = db.withTransaction {
        val id = paintings.insert(saved.toPainting())
        fun path(photo: BackupPhoto) = "${ShotFiles.paintingDir(id)}/${photo.name}"
        val reference = photos.firstOrNull { it.name == saved.reference }
        if (reference != null) paintings.setReferencePhoto(id, path(reference))
        else paintings.resetCanvas(id, photos.firstOrNull()?.let(::path))
        for (photo in photos) {
            sessions.insert(
                Session(
                    paintingId = id, takenAt = Instant.ofEpochMilli(photo.takenAt), originalPath = path(photo), note = photo.note,
                    aeLocked = photo.aeLocked, awbLocked = photo.awbLocked, keepCut = photo.keepCut, corrections = photo.toCorrections(),
                ),
            )
            place(photo, path(photo))
        }
    }

    /** Annulla «Finito». */
    suspend fun reopenPainting(id: Long) = paintings.reopen(id)

    /** Gira di un quarto di giro tutte le foto e il video. */
    suspend fun rotatePainting(id: Long) = paintings.rotate(id)

    /** Come era tenuto il telefono alla prima foto; dalla seconda in poi non cambia nulla. */
    suspend fun setInitialRotation(id: Long, degrees: Int) = paintings.setInitialRotation(id, degrees)

    suspend fun renamePainting(id: Long, title: String) = paintings.rename(id, title)

    /** Date e link scritti da lei. La fine vale solo per un quadro finito. */
    suspend fun updateDetails(id: Long, startedAt: Instant, finishedAt: Instant?, purchasedOn: LocalDate?, link: String?) =
        paintings.updateDetails(id, startedAt, finishedAt, purchasedOn, link)

    /** Elimina per sempre il quadro e tutte le sue foto. I file dopo le righe: a metà restano file orfani, mai foto mancanti. */
    suspend fun deletePainting(id: Long) {
        paintings.delete(id)
        onPaintingDeleted(id)
    }
}
