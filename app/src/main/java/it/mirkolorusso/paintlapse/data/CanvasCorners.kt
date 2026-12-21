package it.mirkolorusso.paintlapse.data

import androidx.room.ColumnInfo

/**
 * Angoli della tela nella foto di riferimento, in coordinate normalizzate 0..1
 * (x / larghezza, y / altezza): restano validi se la foto viene ridimensionata.
 * Ordine: alto-sx, alto-dx, basso-dx, basso-sx. Incorporata in `painting` (colonne `corner_*`).
 */
data class CanvasCorners(
    @ColumnInfo(name = "tl_x") val topLeftX: Double,
    @ColumnInfo(name = "tl_y") val topLeftY: Double,
    @ColumnInfo(name = "tr_x") val topRightX: Double,
    @ColumnInfo(name = "tr_y") val topRightY: Double,
    @ColumnInfo(name = "br_x") val bottomRightX: Double,
    @ColumnInfo(name = "br_y") val bottomRightY: Double,
    @ColumnInfo(name = "bl_x") val bottomLeftX: Double,
    @ColumnInfo(name = "bl_y") val bottomLeftY: Double,
)
