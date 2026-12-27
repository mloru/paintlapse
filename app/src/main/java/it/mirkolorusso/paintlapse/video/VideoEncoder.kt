package it.mirkolorusso.paintlapse.video

import android.media.MediaCodec
import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.IOException

private const val BIT_RATE = 8_000_000
private const val WAIT_MICROS = 10_000L

/** Giri a vuoto prima di dichiarare bloccato l'encoder: circa 10 secondi. */
private const val MAX_IDLE = 1_000

/** Scrive un MP4 H.264 un fotogramma alla volta. Paragone PHP: un `XMLWriter` in streaming, dove però l'output arriva in ritardo sull'input. */
class VideoEncoder(output: File, width: Int, height: Int) : AutoCloseable {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    private val muxer: MediaMuxer
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var frame = 0L

    init {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, VIDEO_FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
            setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
            setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
        }
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            muxer = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            codec.start()
        } catch (e: Exception) {
            codec.release()
            throw e
        }
    }

    fun add(yuv: YuvFrame) {
        val index = nextInput()
        // La dimensione va letta prima: chiedere il buffer dopo l'immagine la renderebbe non valida.
        val size = codec.getInputBuffer(index)!!.capacity()
        yuv.writeTo(codec.getInputImage(index) ?: throw IOException("encoder senza accesso ai fotogrammi"))
        codec.queueInputBuffer(index, 0, size, timestamp(), 0)
        frame++
        drain(untilEnd = false)
    }

    /** Chiude il file: senza, l'MP4 resta senza indice e non si apre. */
    fun finish() {
        codec.queueInputBuffer(nextInput(), 0, 0, timestamp(), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain(untilEnd = true)
        muxer.stop()
    }

    private fun timestamp() = frame * 1_000_000 / VIDEO_FPS

    private fun nextInput(): Int {
        repeat(MAX_IDLE) {
            val index = codec.dequeueInputBuffer(WAIT_MICROS)
            if (index >= 0) return index
            drain(untilEnd = false)
        }
        throw IOException("encoder bloccato in ingresso")
    }

    private fun drain(untilEnd: Boolean) {
        var idle = 0
        while (true) {
            val index = codec.dequeueOutputBuffer(info, if (untilEnd) WAIT_MICROS else 0)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!untilEnd) return
                    if (++idle > MAX_IDLE) throw IOException("encoder bloccato in uscita")
                }
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                }
                index >= 0 -> {
                    idle = 0
                    // I parametri del codec sono già nella traccia: non vanno scritti anche come fotogramma.
                    val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (info.size > 0 && !config) muxer.writeSampleData(track, codec.getOutputBuffer(index)!!, info)
                    val ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(index, false)
                    if (ended) return
                }
            }
        }
    }

    override fun close() {
        runCatching { codec.stop() }
        codec.release()
        runCatching { muxer.release() } // lancia se non è mai partito
    }
}
