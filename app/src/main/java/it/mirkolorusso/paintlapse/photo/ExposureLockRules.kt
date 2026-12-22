package it.mirkolorusso.paintlapse.photo

import android.hardware.camera2.CaptureResult

/**
 * Regole del blocco di esposizione (AE) e bilanciamento del bianco (AWB), senza toccare Camera2: sono funzioni pure su
 * numeri e booleani, quindi si provano con un test JVM. Il glue con la fotocamera è in `camera/ExposureLocker.kt`.
 *
 * Idea chiave: **richiesto ≠ ottenuto**. Chiedere `CONTROL_AE_LOCK = true` non garantisce che l'HAL lo rispetti; si registra
 * solo ciò che il `CaptureResult` conferma. Paragone PHP: non basta il 200 della chiamata a un'API, si legge il corpo della risposta.
 */

/** Quali blocchi la fotocamera dichiara di poter fare (`CONTROL_AE_LOCK_AVAILABLE`, `CONTROL_AWB_LOCK_AVAILABLE`). */
data class LockSupport(val ae: Boolean = false, val awb: Boolean = false) {
    val any: Boolean get() = ae || awb
}

/** Una caratteristica assente (null) conta come «non disponibile»: meglio scattare senza blocco che dare per scontato. */
fun lockSupport(aeAvailable: Boolean?, awbAvailable: Boolean?): LockSupport =
    LockSupport(ae = aeAvailable == true, awb = awbAvailable == true)

/**
 * Ciò che un `CaptureResult` dice di AE/AWB: cosa era stato richiesto (`request[CONTROL_AE_LOCK]`) e in che stato si trova
 * il 3A (`result[CONTROL_AE_STATE]`). `null` = il campo non c'era. Tempo di esposizione e ISO servono solo al log.
 */
data class LockReading(
    val aeRequested: Boolean? = null,
    val aeState: Int? = null,
    val awbRequested: Boolean? = null,
    val awbState: Int? = null,
    val exposureTimeNs: Long? = null,
    val iso: Int? = null,
) {
    /** Bloccata davvero: richiesta **e** in stato `LOCKED`. */
    val aeConfirmed: Boolean get() = aeRequested == true && aeState == CaptureResult.CONTROL_AE_STATE_LOCKED
    val awbConfirmed: Boolean get() = awbRequested == true && awbState == CaptureResult.CONTROL_AWB_STATE_LOCKED

    /** Il blocco confermato, nella forma che si salva nella `Session`. */
    val confirmed: ExposureLock get() = ExposureLock(ae = aeConfirmed, awb = awbConfirmed)
}

/**
 * Il blocco confermato per lo scatto, confrontato con la lettura [locked] presa dall'anteprima appena bloccata.
 *
 * In `MAXIMIZE_QUALITY` CameraX fa partire una misurazione (precapture) prima della foto: il Pixel 10a riporta allora
 * `PRECAPTURE` e non `LOCKED`, pur senza cambiare l'esposizione (come promette la documentazione di `CONTROL_AE_LOCK`).
 * Quello stato vale come bloccato solo se tempo e ISO sono identici a quelli dell'anteprima bloccata.
 */
fun LockReading.confirmedAgainst(locked: LockReading?): ExposureLock {
    val sameExposure = locked != null && locked.aeConfirmed &&
        exposureTimeNs != null && exposureTimeNs == locked.exposureTimeNs &&
        iso != null && iso == locked.iso
    val heldDuringPrecapture = aeRequested == true && aeState == CaptureResult.CONTROL_AE_STATE_PRECAPTURE && sameExposure
    return confirmed.copy(ae = aeConfirmed || heldDuringPrecapture)
}

/** Tutti i blocchi che volevamo (e che sono disponibili) sono confermati: si può smettere di aspettare. */
fun LockReading?.satisfies(wanted: LockSupport): Boolean =
    this != null && (!wanted.ae || aeConfirmed) && (!wanted.awb || awbConfirmed)

/** Da dove viene la conferma registrata. */
enum class ReadingSource { STILL, PREVIEW, NONE }

/**
 * Sceglie la lettura da registrare: quella dello scatto vero (`STILL`) se c'è, perché dice se anche lo scatto in
 * `MAXIMIZE_QUALITY` ha rispettato il blocco; altrimenti l'ultima conferma dell'anteprima (`PREVIEW`); altrimenti niente.
 */
fun chooseReading(still: LockReading?, preview: LockReading?): Pair<LockReading?, ReadingSource> = when {
    still != null -> still to ReadingSource.STILL
    preview != null -> preview to ReadingSource.PREVIEW
    else -> null to ReadingSource.NONE
}

/** Il ramo della pipeline immagini (punto 4 di CLAUDE.md) che la sessione richiederà. */
enum class LockBranch {
    /** AE e AWB confermati: nessuna normalizzazione richiesta dal blocco. */
    LOCKED,

    /** Uno solo confermato: serve comunque la normalizzazione. */
    PARTIAL,

    /** Nessun blocco: normalizzazione in Lab (feature 2). */
    NORMALIZATION,
}

fun branchOf(lock: ExposureLock): LockBranch = when {
    lock.ae && lock.awb -> LockBranch.LOCKED
    lock.ae || lock.awb -> LockBranch.PARTIAL
    else -> LockBranch.NORMALIZATION
}
