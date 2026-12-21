package it.mirkolorusso.paintlapse.update

private val HEX = "0123456789abcdef".toCharArray()

/** Esadecimale minuscolo, come `sha256sum`. */
fun ByteArray.toHex(): String {
    val out = CharArray(size * 2)
    for (i in indices) {
        val b = this[i].toInt() and 0xFF
        out[i * 2] = HEX[b ushr 4]
        out[i * 2 + 1] = HEX[b and 0x0F]
    }
    return String(out)
}
