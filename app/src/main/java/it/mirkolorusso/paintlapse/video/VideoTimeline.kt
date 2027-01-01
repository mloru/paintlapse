package it.mirkolorusso.paintlapse.video

import kotlin.math.roundToInt

const val VIDEO_FPS = 30

/** Come si passa da una foto alla successiva. */
enum class Transition { STOP_MOTION, DISSOLVE }

/** Una foto nel video: [fade] fotogrammi di dissolvenza dalla precedente, poi [hold] fotogrammi ferma. */
data class Step(val photo: Int, val fade: Int, val hold: Int)

/** Tempi in secondi (CLAUDE.md, feature 3): prima e ultima foto non dipendono dal ritmo. */
private const val FIRST = 1.2
private const val LAST = 2.5

/** Secondi di una foto: [fade] di dissolvenza, poi [hold] ferma. */
private data class Tempo(val hold: Double, val fade: Double = 0.0)

private fun tempo(transition: Transition, timing: Timing): Tempo = when (transition) {
    Transition.STOP_MOTION -> when (timing.pace) {
        Pace.SLOW -> Tempo(0.8)
        Pace.NORMAL -> Tempo(0.4)
        Pace.FAST -> Tempo(0.2)
        Pace.CUSTOM -> Tempo(timing.photo / 10.0)
    }
    Transition.DISSOLVE -> when (timing.pace) {
        Pace.SLOW -> Tempo(0.9, 0.8)
        Pace.NORMAL -> Tempo(0.45, 0.4)
        Pace.FAST -> Tempo(0.25, 0.2)
        Pace.CUSTOM -> Tempo(timing.photo / 10.0, timing.fade / 10.0)
    }
}

/** Scaletta del video: la tela vuota resta un po', le sessioni scorrono, il quadro finale resta di più (mai meno delle altre foto). */
fun timeline(photos: Int, transition: Transition, timing: Timing = Timing()): List<Step> {
    require(photos >= 2) { "servono almeno due foto, ricevute $photos" }
    val tempo = tempo(transition, timing)
    val fade = frames(tempo.fade)
    val hold = frames(tempo.hold)
    return List(photos) { i ->
        when (i) {
            0 -> Step(0, 0, maxOf(hold, frames(FIRST)))
            photos - 1 -> Step(i, fade, maxOf(hold, frames(LAST)))
            else -> Step(i, fade, hold)
        }
    }
}

fun List<Step>.totalFrames(): Int = sumOf { it.fade + it.hold }

/** Durata del video, arrotondata al secondo. */
fun videoSeconds(photos: Int, transition: Transition, timing: Timing): Int =
    (timeline(photos, transition, timing).totalFrames() / VIDEO_FPS.toDouble()).roundToInt()

/** Avanzamento morbido 0..1: parte e arriva piano. */
fun smoothstep(t: Double): Double = t.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }

private fun frames(seconds: Double) = (seconds * VIDEO_FPS).roundToInt()
