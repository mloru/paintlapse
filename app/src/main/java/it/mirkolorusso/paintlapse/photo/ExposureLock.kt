package it.mirkolorusso.paintlapse.photo

/**
 * Blocco di esposizione (AE) e bilanciamento del bianco (AWB) **confermato** dalla fotocamera allo scatto (vedi
 * [LockReading]): finisce nel record della sessione. `false`/`false` = ramo «normalizzazione della luce» (feature 2).
 */
data class ExposureLock(val ae: Boolean = false, val awb: Boolean = false)
