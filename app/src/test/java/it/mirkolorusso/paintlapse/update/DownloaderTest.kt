package it.mirkolorusso.paintlapse.update

import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DownloaderTest {
    /** Un server che risponde una volta sola, con [status]. */
    private fun errorFor(status: String): UpdateError {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            thread {
                server.accept().use { socket ->
                    val request = socket.getInputStream().bufferedReader()
                    while (!request.readLine().isNullOrEmpty()) Unit
                    socket.getOutputStream().write("HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                }
            }
            return failure("http://127.0.0.1:${server.localPort}/update.json")
        }
    }

    private fun failure(url: String) = assertThrows(UpdateException::class.java) { runBlocking { Downloader().fetchText(url) } }.error

    @Test fun ilServerRispondeMaIlFileNonCeNonEUnProblemaDiRete() {
        for (status in listOf("404 Not Found", "503 Service Unavailable")) {
            val error = errorFor(status)
            assertEquals(status, UpdateError.UNAVAILABLE, error)
            assertEquals("ci riprova da sola", true, error.retryable)
        }
    }

    @Test fun nessunaRispostaEUnProblemaDiRete() {
        val closed = ServerSocket(0).use { it.localPort }
        assertEquals(UpdateError.NETWORK, failure("http://127.0.0.1:$closed/update.json"))
    }
}
