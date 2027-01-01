package it.mirkolorusso.paintlapse.align

import java.io.File
import org.junit.Assume.assumeTrue

/**
 * Le foto vere stanno in `testdata/` (fuori da git): `scripts/prove-allineamento.sh` le copia sull'emulatore.
 * Senza, questi test si saltano.
 */
object PhotoSet {
    private val root = File("/data/local/tmp/paintlapse-foto")

    fun painting(): List<File> = photos("quadro", atLeast = 15)

    fun other(): File = photos("altro", atLeast = 1).first()

    /** Otto foto dal Pixel: nella quarta, quinta e sesta il morsetto del cavalletto fa ombra in cima alla tela. */
    fun easelShadow(): List<File> = photos("cavalletto", atLeast = 8)

    /** Undici foto dal Pixel, con luci diverse: la decima ha la tela tagliata a sinistra. */
    fun cutWithOtherLight(): List<File> = photos("tagliata", atLeast = 11)

    /** Tredici foto dal Pixel: dalla nona in poi c'è sempre la stessa ombra, in basso a destra. */
    fun shadowToTheEnd(): List<File> = photos("ultime", atLeast = 13)

    /** Il primo quadro finito, otto foto dal telefono di destinazione: la prima è la più scura. */
    fun finished(): List<File> = photos("maiale", atLeast = 8)

    /** Il secondo quadro, dal telefono di destinazione: la tela ancora bianca, poi con il fondo verde. */
    fun cat(): List<File> = photos("gatto", atLeast = 2)

    /** Lo stesso quadro già cominciato, dal Pixel: la prima foto di chi non parte dalla tela bianca. */
    fun alreadyStarted(): File = photos("cominciato", atLeast = 1).first()

    private fun photos(name: String, atLeast: Int): List<File> {
        val found = File(root, name).listFiles { f -> f.extension == "jpg" }?.sortedBy { it.name }.orEmpty()
        assumeTrue("foto di prova assenti: usa scripts/prove-allineamento.sh", found.size >= atLeast)
        return found
    }
}
