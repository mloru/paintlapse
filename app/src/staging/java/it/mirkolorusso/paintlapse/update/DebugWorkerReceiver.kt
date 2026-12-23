package it.mirkolorusso.paintlapse.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * SOLO staging: lancia [UpdateWorker] una volta, con gli stessi vincoli del job reale ma con backoff di 10 s.
 * Serve a provare worker, vincolo di rete e retry su emulatore: WorkManager rifiuta di anticipare un job periodico
 * (o un job in backoff) anche con `cmd jobscheduler run`. Si lancia con:
 * `adb shell am broadcast -n it.mirkolorusso.paintlapse/.update.DebugWorkerReceiver` (vedi `scripts/worker-aggiornamento.sh`).
 */
class DebugWorkerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.i(UPDATE_TAG, "prova: worker lanciato a mano (una volta, backoff 10 s)")
        val request = OneTimeWorkRequestBuilder<UpdateWorker>()
            .setConstraints(updateWorkConstraints())
            .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("aggiornamento-prova", ExistingWorkPolicy.REPLACE, request)
    }
}
