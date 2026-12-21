package it.mirkolorusso.paintlapse.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val UPDATE_TAG = "PaintLapseUpdate"

/** Installa un APK con una sessione `PackageInstaller`. L'esito arriva a [InstallResultReceiver]. */
class UpdateInstaller(private val context: Context) {
    /** Permesso «installa app sconosciute» concesso a questa app? */
    fun canRequestInstalls(): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Abbandona le sessioni vecchie, crea la nuova, copia l'APK e fa `commit`. Chiama [onSessionCreated] con l'id
     * della sessione **prima** del commit (l'esito potrebbe arrivare subito dopo). Ritorna appena il commit è partito.
     */
    suspend fun commit(apk: File, onSessionCreated: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        // Sessioni rimaste da un tentativo precedente (es. conferma mai data) non devono accumularsi.
        installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        var id = -1
        try {
            id = installer.createSession(params)
            Log.i(UPDATE_TAG, "sessione $id creata, ${apk.length()} byte")
            onSessionCreated(id)
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                // FLAG_MUTABLE: il sistema aggiunge gli extra (status, intent di conferma) al nostro intent.
                val pending = PendingIntent.getBroadcast(
                    context, id,
                    Intent(ACTION_INSTALL_RESULT).setClass(context, InstallResultReceiver::class.java),
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                session.commit(pending.intentSender)
            }
        } catch (e: IOException) {
            abandonQuietly(installer, id)
            throw UpdateException(UpdateError.STORAGE, "creazione o copia nella sessione fallita", e)
        } catch (e: RuntimeException) {
            abandonQuietly(installer, id)
            throw UpdateException(UpdateError.INSTALL_FAILED, "sessione/commit fallito: ${e.javaClass.simpleName}: ${e.message}", e)
        }
    }

    private fun abandonQuietly(installer: PackageInstaller, id: Int) {
        if (id >= 0) runCatching { installer.abandonSession(id) }
    }
}
