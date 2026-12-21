package it.mirkolorusso.paintlapse.update

import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Test

class HashingTest {
    @Test fun esadecimaleMinuscoloConZeriIniziali() {
        assertEquals("00ff10a0", byteArrayOf(0x00, 0xFF.toByte(), 0x10, 0xA0.toByte()).toHex())
        assertEquals("", ByteArray(0).toHex())
    }

    @Test fun sha256DiAbcNoto() {
        val d = MessageDigest.getInstance("SHA-256").digest("abc".toByteArray())
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", d.toHex())
    }
}
