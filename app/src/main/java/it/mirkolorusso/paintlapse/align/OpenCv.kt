package it.mirkolorusso.paintlapse.align

import android.util.Log
import org.opencv.android.OpenCVLoader

/** Carica la libreria nativa una volta sola, al primo uso. */
object OpenCv {
    val available: Boolean by lazy {
        OpenCVLoader.initLocal().also { if (!it) Log.e("OpenCv", "OpenCV non disponibile su questo telefono") }
    }
}
