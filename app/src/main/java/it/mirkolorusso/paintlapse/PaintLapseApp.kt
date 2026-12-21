package it.mirkolorusso.paintlapse

import android.app.Application

/** Punto d'ingresso del processo (dichiarato in `AndroidManifest.xml`): crea il container una volta sola. */
class PaintLapseApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.updateCoordinator.schedule()
    }
}
