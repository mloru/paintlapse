package it.mirkolorusso.paintlapse.update

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Errore del motore di aggiornamento, con il motivo già classificato. */
class UpdateException(val error: UpdateError, message: String, cause: Throwable? = null) : Exception(message, cause)

const val MAX_MANIFEST_BYTES = 64 * 1024
const val MAX_APK_BYTES = 150L * 1024 * 1024
private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 30_000

/**
 * HTTP con `HttpURLConnection` (nessuna dipendenza). È I/O **bloccante**: ogni funzione gira in
 * `Dispatchers.IO` e controlla la cancellazione a ogni blocco letto. Paragone PHP: curl/Guzzle sincrono,
 * ma qui il thread chiamante (principale) non viene mai bloccato.
 */
class Downloader : UpdateSource {
    /** Scarica un testo piccolo (il manifest). Oltre [MAX_MANIFEST_BYTES] → TOO_LARGE. */
    override suspend fun fetchText(url: String): String = withContext(Dispatchers.IO) {
        open(url) { conn ->
            val buf = java.io.ByteArrayOutputStream()
            readLoop(conn.inputStream, MAX_MANIFEST_BYTES.toLong()) { b, n -> buf.write(b, 0, n) }
            buf.toString(Charsets.UTF_8.name())
        }
    }

    /**
     * Scarica l'APK in [dest] calcolando l'SHA-256 mentre legge. Restituisce l'SHA-256 (esadecimale).
     * [onProgress] riceve la percentuale (0–100) solo quando cambia, e solo se il server dichiara la lunghezza.
     */
    override suspend fun downloadApk(url: String, dest: File, onProgress: (Int) -> Unit): String = withContext(Dispatchers.IO) {
        open(url) { conn ->
            val total = conn.contentLengthLong
            if (total > MAX_APK_BYTES) throw UpdateException(UpdateError.TOO_LARGE, "Content-Length $total oltre il limite")
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            var lastPercent = -1
            try {
                dest.outputStream().use { out ->
                    readLoop(conn.inputStream, MAX_APK_BYTES) { b, n ->
                        digest.update(b, 0, n)
                        try {
                            out.write(b, 0, n)
                        } catch (e: IOException) {
                            throw UpdateException(UpdateError.STORAGE, "scrittura in cache fallita", e)
                        }
                        done += n
                        if (total > 0) {
                            val p = (done * 100 / total).toInt()
                            if (p != lastPercent) { lastPercent = p; onProgress(p) }
                        }
                    }
                }
            } catch (e: UpdateException) {
                dest.delete()
                throw e
            } catch (e: IOException) {
                dest.delete()
                throw UpdateException(UpdateError.STORAGE, "file in cache non apribile", e)
            } catch (e: Throwable) { // anche la cancellazione: niente file a metà
                dest.delete()
                throw e
            }
            digest.digest().toHex()
        }
    }

    private suspend fun <T> open(url: String, block: suspend (HttpURLConnection) -> T): T {
        val conn = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw UpdateException(UpdateError.NETWORK, "URL non apribile: $url", e)
        }
        try {
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty("Accept-Encoding", "identity") // Content-Length vero, niente gzip
            val code = try { conn.responseCode } catch (e: IOException) {
                throw UpdateException(UpdateError.NETWORK, "connessione fallita: ${e.javaClass.simpleName}", e)
            }
            if (code !in 200..299) throw UpdateException(UpdateError.UNAVAILABLE, "HTTP $code")
            return block(conn)
        } finally {
            conn.disconnect()
        }
    }

    /** Legge a blocchi; errori di lettura → NETWORK, oltre [max] byte → TOO_LARGE. */
    private suspend fun readLoop(input: InputStream, max: Long, onChunk: (ByteArray, Int) -> Unit) {
        val buf = ByteArray(32 * 1024)
        var total = 0L
        try {
            input.use {
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = it.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > max) throw UpdateException(UpdateError.TOO_LARGE, "oltre $max byte")
                    onChunk(buf, n)
                }
            }
        } catch (e: IOException) {
            throw UpdateException(UpdateError.NETWORK, "lettura interrotta: ${e.javaClass.simpleName}", e)
        }
    }
}
