package it.mirkolorusso.paintlapse.video

import kotlin.math.roundToInt

const val VIDEO_FPS = 30

/** Come si passa da una foto alla successiva. */
enum class Transition { STOP_MOTION, DISSOLVE }

/** Una foto nel video: [fade] fotogrammi di dissolvenza dalla precedente, poi [hold] fotogrammi ferma. */
data class Step(val photo: Int, val fade: Int, val hold: Int)

/** Tempi in secondi (CLAUDE.md, feature 3). */
private const val FIRST = 1.2
private const val LAST = 2.5
private const val STOP_MOTION_HOLD = 0.4
private const val DISSOLVE_FADE = 0.4
private const val DISSOLVE_HOLD = 0.45

/** Scaletta del video: la tela vuota resta un po', le sessioni scorrono, il quadro finale resta di più. */
fun timeline(photos: Int, transition: Transition): List<Step> {
    require(photos >= 2) { "servono almeno due foto, ricevute $photos" }
    val fade = if (transition == Transition.DISSOLVE) frames(DISSOLVE_FADE) else 0
    val hold = frames(if (transition == Transition.DISSOLVE) DISSOLVE_HOLD else STOP_MOTION_HOLD)
    return List(photos) { i ->
        when (i) {
            0 -> Step(0, 0, frames(FIRST))
            photos - 1 -> Step(i, fade, frames(LAST))
            else -> Step(i, fade, hold)
        }
    }
}

fun List<Step>.totalFrames(): Int = sumOf { it.fade + it.hold }

/** Avanzamento morbido 0..1: parte e arriva piano. */
fun smoothstep(t: Double): Double = t.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }

private fun frames(seconds: Double) = (seconds * VIDEO_FPS).roundToInt()
