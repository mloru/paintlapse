package it.mirkolorusso.paintlapse.update

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private const val WORK_NAME = "aggiornamento"

/** Versione dell'app installata, letta da `PackageManager` (in staging `BuildConfig` non vede gli override di `-PversionCode`). */
data class InstalledVersion(val code: Long, val name: String)

/**
 * Collega il motore ([UpdateManager]) a chi lo innesca: avvio dell'app, worker giornaliero, pulsanti della UI.
 * Tiene lo scope applicativo: un giro non si interrompe se lei cambia schermata. Nessun retry infinito, nessuna notifica.
 * Paragone PHP: il service che lo scheduler (cron), il controller e il comando artisan chiamano tutti allo stesso modo.
 */
class UpdateCoordinator(
    private val context: Context,
    private val manager: UpdateManager,
    private val store: UpdateStore,
    private val enabled: Boolean,
    private val scope: CoroutineScope,
    /** C'è un'attività visibile? Il worker non deve installare «subito» sotto le mani di lei. */
    private val isAppInForeground: () -> Boolean = { false },
) {
    /** Stato del giro in corso (transitorio). */
    val state: StateFlow<UpdateState> = manager.state

    /** Ultimo esito registrato (persistente). */
    val record: StateFlow<UpdateRecord> = store.record

    fun installedVersion(): InstalledVersion {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return InstalledVersion(info.longVersionCode, info.versionName.orEmpty())
    }

    /** Pianifica il controllo giornaliero (solo rete non a consumo); senza URL del manifest lo cancella. */
    fun schedule() {
        val work = WorkManager.getInstance(context)
        if (!enabled) {
            work.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(24, TimeUnit.HOURS)
            .setConstraints(updateWorkConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        // UPDATE (non KEEP): una modifica futura ai vincoli arriva anche a chi ha già il job; non azzera il periodo.
        work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    private var startChecked = false

    /**
     * Alla creazione dell'attività principale: controllo senza bloccare la UI. [isRecreation] = l'attività è stata
     * ricreata (rotazione, o ripristino dopo che il sistema ha ucciso il processo). Nel primo caso il processo ha già
     * controllato e non si ripete; nel secondo il processo è nuovo e si controlla.
     */
    @Synchronized
    fun checkOnStart(isRecreation: Boolean) {
        if (isRecreation && startChecked) return
        startChecked = true
        val installed = installedVersion().code
        store.update { if (it.lastLaunchedVersion == 0L) it.copy(lastLaunchedVersion = installed) else it }
        scope.launch { autoCheck("avvio") { InstallTiming.WHEN_APP_CLOSED } }
    }

    /** Tornando all'app: se serviva il permesso «app sconosciute» e ora c'è, si ricontrolla. */
    fun onResume() {
        if (store.record.value.outcome == UpdateOutcome.NEEDS_PERMISSION && context.packageManager.canRequestPackageInstalls()) {
            scope.launch { autoCheck("ritorno dalle impostazioni") { InstallTiming.WHEN_APP_CLOSED } }
        }
    }

    /** Chiamato dal worker. Il risultato dice a WorkManager se riprovare (vedi [workerDecision]). */
    suspend fun runFromWorker(runAttemptCount: Int): WorkerDecision {
        // App in background: nessuno la usa, si installa subito (la differita resterebbe in attesa di un passaggio
        // primo piano → sfondo che potrebbe non arrivare mai). App visibile: differita, scatta quando lei esce.
        // La scelta si fa al commit, non all'inizio: durante il download lei può aver aperto l'app.
        val result = autoCheck("worker (tentativo $runAttemptCount)", fromWorker = true) {
            if (isAppInForeground()) InstallTiming.WHEN_APP_CLOSED else InstallTiming.NOW
        }
        return workerDecision(result, runAttemptCount).also { Log.i(UPDATE_TAG, "worker: esito=$result decisione=$it") }
    }

    /** «Controlla ora»: controllo manuale, non salta nessuna versione; installa quando l'app si chiude. */
    fun checkNow() {
        Log.i(UPDATE_TAG, "trigger=manuale (controlla ora)")
        scope.launch { manager.checkAndInstall({ InstallTiming.WHEN_APP_CLOSED }, skipVersionCode = null) }
    }

    /** «Installa ora» / «Riprova»: installa subito (l'app si chiude per qualche secondo). */
    fun installNow() {
        Log.i(UPDATE_TAG, "trigger=manuale (aggiorna ora)")
        scope.launch { manager.checkAndInstall({ InstallTiming.NOW }, skipVersionCode = null) }
    }

    /** «Ho capito» sul banner dell'esito: non riappare finché l'esito non cambia. */
    fun dismissBanner() = store.update { it.copy(dismissedKey = dismissKey(it)) }

    /** Avviso «aggiornata alla versione X» chiuso, o novità lette: fino al prossimo aggiornamento non torna. */
    fun acknowledgeUpdated(installed: Long) {
        store.update { it.copy(lastLaunchedVersion = installed) }
    }

    private suspend fun autoCheck(trigger: String, fromWorker: Boolean = false, timing: () -> InstallTiming): UpdateState {
        if (!enabled) return UpdateState.Disabled // release senza repository dei rilasci: niente da fare, nemmeno un log
        val installed = installedVersion().code
        val rec = store.record.value
        if (!shouldAutoCheck(rec, installed, System.currentTimeMillis(), fromWorker)) {
            Log.i(UPDATE_TAG, "trigger=$trigger: salto, c'è già un'installazione in attesa (${rec.outcome})")
            return UpdateState.Idle
        }
        Log.i(UPDATE_TAG, "trigger=$trigger")
        return manager.checkAndInstall(timing, skipVersion(rec, installed))
    }
}
