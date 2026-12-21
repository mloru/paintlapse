package it.mirkolorusso.paintlapse.ui.paintings

/** Dati finti, spariranno con Room (unità 07). */
data class PaintingSummary(val id: Long, val title: String, val sessions: Int)

val fakePaintings = listOf(
    PaintingSummary(1, "Girasoli", 12),
    PaintingSummary(2, "Faro al tramonto", 5),
    PaintingSummary(3, "Gatto sul davanzale", 0),
)
