package it.mirkolorusso.paintlapse.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val UPDATE_TAG = "PaintLapseUpdate"

/** Quando installare. L'installazione sostituisce l'app e ne chiude il processo: non deve capitare mentre lei la usa. */
enum class InstallTiming {
    /** Subito: «Aggiorna ora», oppure il worker con l'app in background (nessuno la sta usando). */
    NOW,
    /**
     * Appena l'app passa dal primo piano allo sfondo (avvio dell'app, «Controlla ora»). Il sistema la rivaluta solo a
     * quel passaggio: chiamarla con l'app già in background la lascia in attesa finché lei non riapre e riesce dall'app
     * (provato su emulatore). Se il sistema la rifiuta (non siamo «installer of record», primo aggiornamento dopo
     * `adb install`) si rinuncia: [CommitResult.NOT_ALLOWED].
     */
    WHEN_APP_CLOSED,
}

enum class CommitResult {
    /** Commit immediato: l'esito arriva a breve a [InstallResultReceiver]. */
    COMMITTED_NOW,
    /** Programmata: l'esito arriverà quando l'app sarà in background, forse in un altro processo. */
    DEFERRED,
    /** Differita rifiutata dal sistema: la sessione è stata abbandonata. */
    NOT_ALLOWED,
}

private val DEFERRED_TIMEOUT_MS = TimeUnit.HOURS.toMillis(24)

/** Installa un APK con una sessione `PackageInstaller`. L'esito arriva a [InstallResultReceiver]. */
class UpdateInstaller(private val context: Context) {
    /** Permesso «installa app sconosciute» concesso a questa app? */
    fun canRequestInstalls(): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Abbandona le sessioni vecchie, crea la nuova, copia l'APK e la conferma secondo [timing] (valutato subito prima del commit). Chiama
     * [onSessionCreated] con l'id della sessione **prima** del commit (l'esito potrebbe arrivare subito dopo).
     * Ritorna appena il commit (o la programmazione) è partito.
     */
    suspend fun commit(apk: File, timing: () -> InstallTiming, onSessionCreated: (Int) -> Unit): CommitResult =
        withContext(Dispatchers.IO) {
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
                }
                // FLAG_MUTABLE: il sistema aggiunge gli extra (status, intent di conferma) al nostro intent.
                val sender = PendingIntent.getBroadcast(
                    context, id,
                    Intent(ACTION_INSTALL_RESULT).setClass(context, InstallResultReceiver::class.java),
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ).intentSender
                // Il timing si decide qui, subito prima del commit (la copia può durare: lei potrebbe aver aperto l'app).
                val chosen = timing()
                Log.i(UPDATE_TAG, "sessione $id: commit con timing=$chosen")
                if (chosen == InstallTiming.NOW) commitNow(installer, id, sender) else commitDeferred(installer, id, sender)
            } catch (e: IOException) {
                abandonQuietly(installer, id)
                throw UpdateException(UpdateError.STORAGE, "creazione o copia nella sessione fallita", e)
            } catch (e: RuntimeException) {
                abandonQuietly(installer, id)
                throw UpdateException(UpdateError.INSTALL_FAILED, "sessione/commit fallito: ${e.javaClass.simpleName}: ${e.message}", e)
            }
        }

    private fun commitNow(installer: PackageInstaller, id: Int, sender: IntentSender): CommitResult {
        installer.openSession(id).use { it.commit(sender) }
        return CommitResult.COMMITTED_NOW
    }

    private fun commitDeferred(installer: PackageInstaller, id: Int, sender: IntentSender): CommitResult {
        val constraints = PackageInstaller.InstallConstraints.Builder().setAppNotForegroundRequired().build()
        return try {
            installer.commitSessionAfterInstallConstraintsAreMet(id, sender, constraints, DEFERRED_TIMEOUT_MS)
            Log.i(UPDATE_TAG, "sessione $id programmata: si installa quando l'app non è in primo piano")
            CommitResult.DEFERRED
        } catch (e: RuntimeException) {
            // Di solito SecurityException: non siamo «installer of record» (primo aggiornamento dopo `adb install`).
            // Qualunque altro errore dell'API differita (non provata su tutti i telefoni) vale lo stesso: si torna a
            // «Aggiorna ora» e al worker, invece di un fallimento non riprovabile che farebbe saltare la versione.
            Log.w(UPDATE_TAG, "installazione differita rifiutata: ${e.javaClass.simpleName}: ${e.message}")
            abandonQuietly(installer, id)
            CommitResult.NOT_ALLOWED
        }
    }

    private fun abandonQuietly(installer: PackageInstaller, id: Int) {
        if (id >= 0) runCatching { installer.abandonSession(id) }
    }
}
