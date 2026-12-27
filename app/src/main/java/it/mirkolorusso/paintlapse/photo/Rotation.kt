package it.mirkolorusso.paintlapse.photo

import android.graphics.Bitmap
import android.graphics.Matrix

/*
 * La schermata di scatto è bloccata in verticale, quindi una foto fatta col telefono coricato si salva coricata. Le foto e i fotogrammi
 * restano così (servono all'overlay e all'allineamento): `Painting.rotation` dice di quanti gradi, in senso orario, girarli quando si
 * mostrano o si montano.
 */

const val QUARTER_TURN = 90

/** Valori fuori posto (una copia modificata a mano) valgono «dritta». */
fun validRotation(degrees: Int): Int = if (degrees in setOf(0, 90, 180, 270)) degrees else 0

fun swapsSides(degrees: Int): Boolean = degrees % 180 != 0

fun PixelSize.rotated(degrees: Int): PixelSize = if (swapsSides(degrees)) PixelSize(height, width) else this

/**
 * Di quanto girare una foto scattata con il telefono inclinato di [deviceDegrees] in senso orario (`OrientationEventListener`, 0..359).
 * Telefono piatto o inclinazione ignota (-1): null.
 */
fun rotationForDevice(deviceDegrees: Int): Int? =
    if (deviceDegrees !in 0..359) null else (deviceDegrees + 45) / 90 % 4 * 90

fun Bitmap.rotated(degrees: Int): Bitmap {
    if (degrees == 0) return this
    return Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
}
