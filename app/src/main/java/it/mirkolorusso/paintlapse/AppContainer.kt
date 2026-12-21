package it.mirkolorusso.paintlapse

import android.content.Context
import it.mirkolorusso.paintlapse.update.ApkInspector
import it.mirkolorusso.paintlapse.update.Downloader
import it.mirkolorusso.paintlapse.update.UpdateInstaller
import it.mirkolorusso.paintlapse.update.UpdateManager
import java.io.File

/**
 * Dependency injection a mano: qui si costruiscono gli oggetti condivisi dell'app.
 * Paragone PHP: il service container di Laravel, ma scritto esplicitamente e senza magia.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val updateManager: UpdateManager by lazy {
        UpdateManager(
            manifestUrl = BuildConfig.UPDATE_MANIFEST_URL,
            workDir = File(appContext.cacheDir, "update"),
            downloader = Downloader(),
            inspector = ApkInspector(appContext),
            installer = UpdateInstaller(appContext),
        )
    }
}
