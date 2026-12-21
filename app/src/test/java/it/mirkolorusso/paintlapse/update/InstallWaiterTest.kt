package it.mirkolorusso.paintlapse.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test

class InstallWaiterTest {
    private val ok = UpdateState.Installed
    private val abortito = UpdateState.Failed(UpdateError.ABORTED, 2)

    @Test fun esitoDellaSessioneInAttesaCompletaIlGiro() {
        val w = InstallWaiter()
        val p = w.register(7, 2)
        assertTrue(w.deliver(7, ok, roundRunning = true))
        assertTrue(p.result.isCompleted)
        assertEquals(ok, runBlocking { p.result.await() })
    }

    @Test fun esitoDiUnaSessioneVecchiaNonToccaIlGiroNuovo() {
        val w = InstallWaiter()
        val p = w.register(8, 3)
        assertFalse(w.deliver(7, abortito, roundRunning = true))
        assertFalse(p.result.isCompleted)
    }

    @Test fun primaDellaRegistrazioneGliEsitiVecchiSiIgnorano() {
        val w = InstallWaiter()
        assertFalse(w.deliver(7, abortito, roundRunning = true))
    }

    @Test fun esitoTardivoSenzaGiroSiApplica() {
        val w = InstallWaiter()
        assertTrue(w.deliver(7, ok, roundRunning = false))
        w.register(9, 4); w.clear()
        assertNull(w.current())
        assertTrue(w.deliver(9, ok, roundRunning = false))
    }
}
