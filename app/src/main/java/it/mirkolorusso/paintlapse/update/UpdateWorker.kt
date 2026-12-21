package it.mirkolorusso.paintlapse.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.WorkerParameters
import it.mirkolorusso.paintlapse.PaintLapseApp

/**
 * Controllo giornaliero in background (vincoli: rete non a consumo, batteria e spazio non bassi).
 * Risponde `retry()` solo per errori riprovabili e al massimo 2 volte; mai `failure()`.
 * Paragone PHP: un job in coda lanciato dallo scheduler di Laravel.
 */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val coordinator = (applicationContext as PaintLapseApp).container.updateCoordinator
        return when (coordinator.runFromWorker(runAttemptCount)) {
            WorkerDecision.RETRY -> Result.retry()
            WorkerDecision.SUCCESS -> Result.success()
        }
    }
}

/** Vincoli del controllo in background: rete non a consumo (CLAUDE.md), batteria e spazio non bassi. */
fun updateWorkConstraints(): Constraints = Constraints.Builder()
    .setRequiredNetworkType(NetworkType.UNMETERED)
    .setRequiresBatteryNotLow(true)
    .setRequiresStorageNotLow(true)
    .build()
