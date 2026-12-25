package it.mirkolorusso.paintlapse.backup

import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import it.mirkolorusso.paintlapse.PaintLapseApp
import java.io.IOException

private const val WORK_NAME = "copia"

/** Aggiorna la copia di sicurezza. Se non riesce lo si vede nell'app; si riprova alla prossima modifica o al prossimo avvio. */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as PaintLapseApp).container
        val store = container.backupStore
        val folder = store.settings.value.folder ?: return Result.success()
        try {
            container.backupManager.backUp(DocumentFolder(applicationContext, folder.toUri()), store.ownId)
            store.onResult(System.currentTimeMillis())
        } catch (e: IOException) {
            Log.w("Copia", "copia non riuscita", e)
            store.onResult(null)
        }
        return Result.success()
    }
}

fun enqueueBackup(context: Context) {
    WorkManager.getInstance(context).enqueueUniqueWork(
        WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<BackupWorker>().build(),
    )
}
