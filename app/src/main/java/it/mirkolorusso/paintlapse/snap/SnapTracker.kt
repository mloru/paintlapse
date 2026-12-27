package it.mirkolorusso.paintlapse.snap

import it.mirkolorusso.paintlapse.align.Point2
import it.mirkolorusso.paintlapse.align.Quad

/** Larghezza di foto e anteprima, con il lato lungo uguale a 1: le distanze sono frazioni del lato lungo. */
const val FRAME_ASPECT = 3.0 / 4.0

/**
 * Ci si aggancia sotto la prima soglia e ci si sgancia sopra la seconda: con una sola, al confine il contorno lampeggerebbe. A mano libera
 * l'1,5% di prima era quasi impossibile da centrare (prova di Mirko, 27/12/2026); al resto pensa l'allineamento.
 */
private const val SNAP_ENTER = 0.03
private const val SNAP_EXIT = 0.05

/** Mediana sugli ultimi fotogrammi: su certe foto il riconoscimento salta per un attimo a un bordo vicino. */
private const val SMOOTHING_FRAMES = 3

/** Per quanto si crede ancora all'ultima posizione quando la tela non si riconosce. */
private const val LOST_AFTER_MILLIS = 700L

data class SnapState(
    /** Contorno da disegnare, in unità del lato lungo; null = niente. */
    val outline: Quad? = null,
    val snapped: Boolean = false,
    /** Agganciato proprio adesso: un colpetto, uno solo. */
    val justSnapped: Boolean = false,
    /** Dove portare il contorno: la tela nello scatto da ripetere; null al primo scatto. */
    val target: Quad? = null,
    /** L'angolo più lontano dal suo posto, in frazione del lato lungo; null se non c'è niente da confrontare. */
    val distance: Double? = null,
)

/**
 * La «calamita»: confronta la tela inquadrata con [target], quella dello scatto da ripetere. Senza [target] (primo scatto) dà solo il
 * contorno. Classe pura, senza Android: si prova con una sequenza di posizioni finte.
 */
class SnapTracker(private val target: Quad?) {
    private val recent = ArrayDeque<Quad>()
    private var lastSeenAt = 0L
    private var snapped = false

    fun update(seen: Quad?, now: Long): SnapState {
        if (seen != null) {
            recent += seen
            if (recent.size > SMOOTHING_FRAMES) recent.removeFirst()
            lastSeenAt = now
        } else if (now - lastSeenAt > LOST_AFTER_MILLIS) {
            recent.clear()
        }
        if (recent.isEmpty()) {
            snapped = false
            return SnapState(target = target)
        }
        val current = median(recent)
        val goal = target ?: return SnapState(current)
        val distance = current.points.zip(goal.points).maxOf { (a, b) -> a.distanceTo(b) }
        val before = snapped
        snapped = distance < if (before) SNAP_EXIT else SNAP_ENTER
        return SnapState(if (snapped) goal else current, snapped, justSnapped = snapped && !before, goal, distance)
    }

    private fun median(quads: List<Quad>): Quad {
        fun corner(of: (Quad) -> Point2) = Point2(middle(quads.map { of(it).x }), middle(quads.map { of(it).y }))
        return Quad(corner { it.tl }, corner { it.tr }, corner { it.br }, corner { it.bl })
    }

    private fun middle(values: List<Double>) = values.sorted()[values.size / 2]
}
