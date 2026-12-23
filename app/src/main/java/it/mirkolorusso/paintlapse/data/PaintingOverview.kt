package it.mirkolorusso.paintlapse.data

import java.time.Instant

/**
 * Riga della lista: un quadro con il numero delle sue sessioni. Non è un'entità (nessuna tabella, schema invariato):
 * Room riempie questa classe dalle colonne della query di [PaintingDao.observeOverviews], abbinate per nome.
 * Paragone PHP: un DTO costruito da una `select` con `join` + `group by`, non un modello Eloquent.
 */
data class PaintingOverview(
    val id: Long,
    val title: String,
    val startedAt: Instant,
    val status: PaintingStatus,
    val sessionCount: Int,
)
