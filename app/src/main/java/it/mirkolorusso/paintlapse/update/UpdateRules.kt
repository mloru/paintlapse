package it.mirkolorusso.paintlapse.update

import java.util.concurrent.TimeUnit

/** Quante volte il worker può chiedere un nuovo tentativo dopo un errore riprovabile (3 esecuzioni in tutto). */
const val MAX_WORKER_RETRIES = 2

/** Dopo quanto un esito «in attesa» (programmata, da confermare) non frena più i controlli automatici. */
private val PENDING_GRACE_MS = TimeUnit.HOURS.toMillis(24)

enum class WorkerDecision { SUCCESS, RETRY }

/**
 * Cosa risponde il worker a WorkManager. Mai `failure()`: un errore non riprovabile non deve fermare il job
 * periodico di domani. Si riprova se l'errore lo è, oppure se un altro giro era in corso (stato transitorio:
 * il controllo di oggi non è stato fatto), e solo finché i tentativi non sono finiti: niente retry infinito.
 */
fun workerDecision(state: UpdateState, runAttemptCount: Int): WorkerDecision {
    val retryable = (state is UpdateState.Failed && state.error.retryable) || isBusy(state)
    return if (retryable && runAttemptCount < MAX_WORKER_RETRIES) WorkerDecision.RETRY else WorkerDecision.SUCCESS
}

/** Stato transitorio di un giro in corso: chi lo legge deve capire «occupato», non «esito». */
fun isBusy(state: UpdateState): Boolean =
    state is UpdateState.Checking || state is UpdateState.Downloading || state is UpdateState.Installing

/** Esiti in cui c'è un aggiornamento valido che aspetta solo di essere installato. */
private val READY = setOf(UpdateOutcome.SCHEDULED, UpdateOutcome.READY_TO_INSTALL, UpdateOutcome.NEEDS_USER_ACTION)

/**
 * Traduce uno stato del motore nel record da salvare; `null` per gli stati che non sono un esito.
 * [installedVersionCode] serve a non tenere come «pronto» un aggiornamento ormai installato.
 */
fun recordFor(state: UpdateState, now: Long, previous: UpdateRecord, installedVersionCode: Long = 0): UpdateRecord? {
    if (state is UpdateState.Failed && state.error.retryable && previous.outcome in READY && !isStale(previous, installedVersionCode)) {
        // Un controllo andato a vuoto non cancella ciò che è già pronto. L'istante resta quello di prima: il prossimo controllo non slitta.
        // Dopo il TIMEOUT invece la sessione del sistema non c'è più: resta il file, da installare a mano o dal worker.
        return if (state.error == UpdateError.TIMEOUT) previous.copy(outcome = UpdateOutcome.READY_TO_INSTALL, error = null, at = now)
        else previous.copy(error = state.error)
    }
    fun r(outcome: UpdateOutcome, error: UpdateError? = null, vc: Long? = null) =
        previous.copy(outcome = outcome, error = error, versionCode = vc, at = now)
    // Esito tardivo di una differita (arriva quando nessun giro lo aspetta): non conosce la versione, ma la
    // «programmata» che sostituisce sì. Senza, `skipVersion` non la salterebbe e l'errore verrebbe coperto.
    val lateVersion = previous.versionCode.takeIf { previous.outcome == UpdateOutcome.SCHEDULED }
    return when (state) {
        UpdateState.UpToDate -> r(UpdateOutcome.UP_TO_DATE)
        UpdateState.NeedsPermission -> r(UpdateOutcome.NEEDS_PERMISSION)
        is UpdateState.NeedsUserAction -> r(UpdateOutcome.NEEDS_USER_ACTION, vc = state.versionCode ?: lateVersion)
        is UpdateState.ReadyToInstall -> r(UpdateOutcome.READY_TO_INSTALL, vc = state.versionCode)
        is UpdateState.Scheduled -> r(UpdateOutcome.SCHEDULED, vc = state.versionCode)
        UpdateState.Installed -> r(UpdateOutcome.INSTALLED, vc = previous.versionCode)
        is UpdateState.Failed -> r(UpdateOutcome.FAILED, state.error, state.versionCode ?: lateVersion)
        UpdateState.Disabled, UpdateState.Idle -> null
        UpdateState.Checking, is UpdateState.Downloading, UpdateState.Installing -> null
    }
}

/** L'esito riguarda una versione già installata (o più vecchia): non c'è più nulla da fare. */
fun isStale(record: UpdateRecord, installedVersionCode: Long): Boolean =
    record.versionCode != null && record.versionCode <= installedVersionCode

/**
 * I trigger automatici (avvio, worker) devono controllare? No se un'installazione è già programmata o in attesa
 * di conferma da meno di 24 h: riscaricare l'APK a ogni apertura sarebbe spreco (e annullerebbe la sessione).
 * Eccezione per il worker: `READY_TO_INSTALL` (primo aggiornamento dopo `adb install`, dove la differita non è
 * consentita) non lo ferma, perché è il worker a poterlo installare da solo, a app chiusa.
 */
fun shouldAutoCheck(record: UpdateRecord, installedVersionCode: Long, now: Long, fromWorker: Boolean = false): Boolean {
    val blocking = buildSet {
        add(UpdateOutcome.SCHEDULED)
        add(UpdateOutcome.NEEDS_USER_ACTION)
        if (!fromWorker) add(UpdateOutcome.READY_TO_INSTALL)
    }
    val waiting = record.outcome in blocking && !isStale(record, installedVersionCode)
    return !(waiting && now - record.at < PENDING_GRACE_MS)
}

/**
 * Versione che i trigger automatici non devono riscaricare: quella già fallita in modo **non** riprovabile
 * (hash errato, firma diversa, conferma annullata…). I pulsanti manuali non la saltano.
 */
fun skipVersion(record: UpdateRecord, installedVersionCode: Long): Long? =
    record.versionCode?.takeIf {
        record.outcome == UpdateOutcome.FAILED && record.error?.retryable == false && it > installedVersionCode
    }

/** Identifica l'esito mostrato: se cambia, il banner chiuso riappare. */
fun dismissKey(record: UpdateRecord): String {
    // Con un aggiornamento pronto l'errore è solo un controllo andato a vuoto: non deve far riapparire un banner chiuso.
    val error = record.error.takeIf { record.outcome == UpdateOutcome.FAILED }
    return "${record.outcome}:$error:${record.versionCode}"
}

/** La versione a cui si riferisce l'esito, con nome e novità, se è ancora da installare. Il permesso mancante non registra la versione. */
fun offeredVersion(record: UpdateRecord, installedVersionCode: Long): OfferedVersion? = record.offered?.takeIf {
    it.code > installedVersionCode &&
        (it.code == record.versionCode || record.outcome == UpdateOutcome.NEEDS_PERMISSION)
}

/** Il banner di questo esito è stato chiuso da lei? */
fun isDismissed(record: UpdateRecord): Boolean = record.dismissedKey == dismissKey(record)

/** L'app è stata aggiornata dall'ultima volta che lei l'ha vista (e non ha ancora toccato «Ho capito»)? */
fun updatedNotice(record: UpdateRecord, installedVersionCode: Long): Boolean =
    record.lastLaunchedVersion in 1 until installedVersionCode
