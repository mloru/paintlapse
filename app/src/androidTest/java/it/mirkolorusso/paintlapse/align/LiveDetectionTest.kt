package it.mirkolorusso.paintlapse.align

import android.os.SystemClock
import android.util.Log
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/** Il riconoscimento dal vivo lavora su fotogrammi 480×640: deve trovare la stessa tela che trova nella foto intera. */
class LiveDetectionTest {
    @Test
    fun suiFotogrammiPiccoliTrovaLaStessaTela() {
        assertTrue(OpenCv.available)
        val times = mutableListOf<Long>()
        val gaps = PhotoSet.painting().mapIndexed { i, file ->
            val full = Imgcodecs.imread(file.path)
            val small = Mat()
            Imgproc.resize(full, small, Size(480.0, 640.0), 0.0, 0.0, Imgproc.INTER_AREA)
            val expected = CanvasDetector.detect(full)?.toQuad(0.75, 1.0)
            val start = SystemClock.elapsedRealtimeNanos()
            val found = CanvasDetector.detect(small)?.toQuad(0.75, 1.0)
            times += (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000
            val gap = if (expected == null || found == null) null else expected.points.zip(found.points).maxOf { (a, b) -> a.distanceTo(b) }
            Log.i("LiveDetection", "foto $i: intera=${expected != null} piccola=${found != null} scarto=$gap ms=${times.last()}")
            gap
        }
        Log.i("LiveDetection", "ms: mediana=${times.sorted()[times.size / 2]} max=${times.max()}")
        assertTrue("trovate: ${gaps.count { it != null }} su ${gaps.size}", gaps.count { it != null } >= gaps.size - 2)
        // Misurato il 26/12/2026: 16 sotto l'1%; in 3 salta a un bordo vicino (fino al 2,8%), per questo SnapTracker usa la mediana.
        assertTrue("scarti: $gaps", gaps.filterNotNull().count { it < 0.01 } >= 16)
        assertTrue("scarti: $gaps", gaps.filterNotNull().all { it < 0.03 })
    }
}
