package it.mirkolorusso.paintlapse.photo

/**
 * Il blocco di esposizione e bilanciamento del bianco attorno a uno scatto. [ShotSaver] lo chiama in quest'ordine:
 * [lock] → scatto → [result] → [unlock] (quest'ultimo anche se lo scatto fallisce o viene cancellato).
 * Paragone PHP: un'interfaccia con tre metodi, come un `LockInterface` con acquire/status/release.
 *
 * Nessun metodo deve lanciare per colpa della fotocamera: un blocco che non riesce non deve mai far perdere lo scatto.
 */
interface ShotExposure {
    /** Mette a fuoco e blocca AE/AWB (quelli disponibili), con tempi massimi. Ritorna comunque, anche se il blocco non è riuscito. */
    suspend fun lock()

    /** Dopo lo scatto: il blocco **confermato** dal risultato della fotocamera, da salvare nella `Session`. */
    suspend fun result(): ExposureLock

    /** Toglie il blocco. Si chiama sempre, in un contesto non cancellabile; gli errori si ignorano (si registrano nel log). */
    suspend fun unlock()
}

/** Nessun blocco: come prima dell'unità 09. Serve ai test. */
object NoExposureLock : ShotExposure {
    override suspend fun lock() = Unit
    override suspend fun result() = ExposureLock()
    override suspend fun unlock() = Unit
}
