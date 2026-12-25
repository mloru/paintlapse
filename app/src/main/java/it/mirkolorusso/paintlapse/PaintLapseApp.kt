package it.mirkolorusso.paintlapse

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.util.concurrent.atomic.AtomicInteger

/** Punto d'ingresso del processo (dichiarato in `AndroidManifest.xml`): crea il container una volta sola. */
class PaintLapseApp : Application() {
    lateinit var container: AppContainer
        private set

    /** Attività «started» (visibili). Zero = l'app è in background, anche se il processo vive. */
    private val startedActivities = AtomicInteger(0)

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) { startedActivities.incrementAndGet() }
            override fun onActivityStopped(activity: Activity) { startedActivities.decrementAndGet() }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        container = AppContainer(this, isAppInForeground = { startedActivities.get() > 0 })
        container.updateCoordinator.schedule()
        container.checkNews()
        container.cleanUpShots()
        container.resumeAlignment()
        container.watchForBackup()
    }
}
