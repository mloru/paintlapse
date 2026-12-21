package it.mirkolorusso.paintlapse.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import it.mirkolorusso.paintlapse.PaintLapseApp

const val ACTION_INSTALL_RESULT = "it.mirkolorusso.paintlapse.INSTALL_RESULT"

/**
 * Riceve l'esito di `PackageInstaller` (arriva come broadcast al `PendingIntent` passato a `commit`).
 * Non esportato: solo il sistema lo raggiunge, tramite il PendingIntent esplicito.
 * Paragone PHP: un webhook di callback, ma interno al telefono.
 */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        Log.i(UPDATE_TAG, "esito installazione: sessione=$sessionId status=$status message=$message")
        (context.applicationContext as PaintLapseApp).container.updateManager.onInstallResult(sessionId, status, confirm)
    }
}
