package it.mirkolorusso.paintlapse.update

import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest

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

/** SHA-256 del contenuto, letto a blocchi: un APK non va caricato tutto in memoria. */
fun File.sha256(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    DigestInputStream(inputStream(), digest).use { input ->
        val buffer = ByteArray(32 * 1024)
        while (input.read(buffer) >= 0) Unit
    }
    return digest.digest().toHex()
}
