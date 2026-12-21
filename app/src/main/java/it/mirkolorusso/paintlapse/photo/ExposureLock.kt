package it.mirkolorusso.paintlapse.photo

/**
 * Blocco di esposizione (AE) e bilanciamento del bianco (AWB) attivo allo scatto: finisce nel record della sessione.
 * Finché l'unità 09 non implementa il blocco vale sempre `false`/`false`, cioè «serve la normalizzazione della luce».
 */
data class ExposureLock(val ae: Boolean = false, val awb: Boolean = false)
