package it.mirkolorusso.paintlapse.align

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import it.mirkolorusso.paintlapse.PaintLapseApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val WORK_NAME = "allineamento"

/** Elabora gli scatti in attesa anche se lei esce dall'app. Paragone PHP: un job in coda, uno alla volta. */
class AlignmentWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        (applicationContext as PaintLapseApp).container.alignmentProcessor.processPending()
        return Result.success()
    }
}

/**
 * Mette in coda un giro. Se uno è già in corso il nuovo parte dopo (APPEND): uno scatto arrivato mentre il giro finiva
 * non viene dimenticato.
 */
fun enqueueAlignment(context: Context) {
    WorkManager.getInstance(context).enqueueUniqueWork(
        WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<AlignmentWorker>().build(),
    )
}

/** True finché c'è un giro in coda o in corso. */
fun alignmentRunning(context: Context): Flow<Boolean> =
    WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(WORK_NAME).map { infos -> infos.any { !it.state.isFinished } }
