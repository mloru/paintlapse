package it.mirkolorusso.paintlapse.update

import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred

/**
 * Un giro di aggiornamento in attesa dell'esito del sistema, legato **a una sessione** `PackageInstaller`.
 * Un solo oggetto immutabile in un [AtomicReference]: lo scrive il thread della coroutine, lo legge il main
 * thread (receiver), senza stati a metà. Paragone PHP: un token di correlazione in una coda di messaggi.
 */
class InstallWaiter {
    class Pending(val sessionId: Int, val versionCode: Long) {
        val result = CompletableDeferred<UpdateState>()
    }

    private val ref = AtomicReference<Pending?>(null)

    /** Registra l'attesa per la sessione [sessionId] (dopo aver abbandonato le vecchie, prima del commit). */
    fun register(sessionId: Int, versionCode: Long): Pending = Pending(sessionId, versionCode).also { ref.set(it) }

    fun clear() = ref.set(null)

    fun current(): Pending? = ref.get()

    /**
     * Gestisce un esito arrivato per [sessionId]. Ritorna `true` se va applicato allo stato.
     * Se il giro è in attesa, completa il deferred solo quando l'id coincide; un esito di un'altra sessione
     * (es. `ABORTED` di una sessione vecchia abbandonata) viene ignorato. Senza attesa e con un giro in
     * corso (fase prima del commit) l'esito è di una sessione vecchia: ignorato. Senza giro: è un esito
     * tardivo legittimo (conferma data dopo il timeout, successo in un processo nuovo) e va applicato.
     */
    fun deliver(sessionId: Int, state: UpdateState, roundRunning: Boolean): Boolean {
        val p = ref.get() ?: return !roundRunning
        if (p.sessionId != sessionId) return false
        p.result.complete(state)
        return true
    }
}
