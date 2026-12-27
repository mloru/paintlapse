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

    private fun photos(name: String, atLeast: Int): List<File> {
        val found = File(root, name).listFiles { f -> f.extension == "jpg" }?.sortedBy { it.name }.orEmpty()
        assumeTrue("foto di prova assenti: usa scripts/prove-allineamento.sh", found.size >= atLeast)
        return found
    }
}
