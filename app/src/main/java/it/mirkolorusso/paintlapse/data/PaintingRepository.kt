package it.mirkolorusso.paintlapse.data

import androidx.room.withTransaction
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * Unico punto di accesso ai dati per il resto dell'app (UI e worker non toccano i DAO).
 * [clock] iniettabile: nei test il tempo è deciso dal test.
 */
class PaintingRepository(
    private val db: AppDatabase,
    private val clock: Clock = Clock.systemUTC(),
    /** Riceve i path relativi dei fotogrammi non più usati, da cancellare dal disco. */
    private val onFramesDiscarded: (List<String>) -> Unit = {},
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
            val frames = sessions.getByPainting(paintingId).mapNotNull { it.alignedPath }
            paintings.setCanvas(
                paintingId, referencePath,
                c.topLeftX, c.topLeftY, c.topRightX, c.topRightY, c.bottomRightX, c.bottomRightY, c.bottomLeftX, c.bottomLeftY,
            )
            sessions.resetAlignment(paintingId)
            frames
        }
        onFramesDiscarded(old)
    }

    /** Registra un fotogramma, ma solo se i bordi sono ancora quelli usati per calcolarlo. False = da buttare. */
    suspend fun setAligned(session: Session, corners: CanvasCorners, path: String, score: Double): Boolean = db.withTransaction {
        if (paintings.getById(session.paintingId)?.corners != corners) return@withTransaction false
        sessions.setAlignment(session.id, path, score, visibleShare = null)
        true
    }

    /** Provato e non riuscito: non si riprova finché non cambiano i bordi. */
    suspend fun markNotAligned(sessionId: Long, score: Double) = sessions.setAlignment(sessionId, null, score, visibleShare = null)

    /** Allineabile, ma manca un pezzo di tela: fuori dal video finché lei non dice di tenerla. */
    suspend fun markCut(sessionId: Long, score: Double, visibleShare: Double) = sessions.setAlignment(sessionId, null, score, visibleShare)

    /** «Tienila così». Dopo va richiesto l'allineamento. */
    suspend fun keepCut(sessionId: Long) = sessions.keepCut(sessionId)

    suspend fun finishPainting(id: Long) = paintings.finish(id, Instant.now(clock))
}
