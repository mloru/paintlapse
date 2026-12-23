package it.mirkolorusso.paintlapse.photo

import android.hardware.camera2.CaptureResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExposureLockRulesTest {
    private val aeLocked = CaptureResult.CONTROL_AE_STATE_LOCKED
    private val awbLocked = CaptureResult.CONTROL_AWB_STATE_LOCKED

    @Test fun caratteristicheNulleNonSonoDisponibili() {
        assertEquals(LockSupport(false, false), lockSupport(null, null))
        assertEquals(LockSupport(true, false), lockSupport(true, null))
        assertEquals(LockSupport(false, true), lockSupport(false, true))
        assertTrue(lockSupport(true, true).any)
        assertFalse(lockSupport(false, false).any)
    }

    @Test fun richiestoSenzaStatoBloccatoNonConta() {
        val r = LockReading(aeRequested = true, aeState = CaptureResult.CONTROL_AE_STATE_CONVERGED, awbRequested = true, awbState = CaptureResult.CONTROL_AWB_STATE_CONVERGED)
        assertEquals(ExposureLock(false, false), r.confirmed)
    }

    @Test fun statoBloccatoSenzaRichiestaNonConta() {
        // Es. lo stato LOCKED rimasto da una richiesta precedente: la richiesta di questo frame era false.
        val r = LockReading(aeRequested = false, aeState = aeLocked, awbRequested = null, awbState = awbLocked)
        assertEquals(ExposureLock(false, false), r.confirmed)
    }

    @Test fun richiestaEStatoBloccatoConfermano() {
        val r = LockReading(aeRequested = true, aeState = aeLocked, awbRequested = true, awbState = awbLocked)
        assertEquals(ExposureLock(true, true), r.confirmed)
    }

    @Test fun conferma_parziale() {
        val r = LockReading(aeRequested = true, aeState = aeLocked, awbRequested = true, awbState = null)
        assertEquals(ExposureLock(true, false), r.confirmed)
    }

    @Test fun precaptureContaSoloSeLEsposizioneNonCambia() {
        val locked = LockReading(aeRequested = true, aeState = aeLocked, exposureTimeNs = 29_993_000, iso = 143)
        val still = locked.copy(aeState = CaptureResult.CONTROL_AE_STATE_PRECAPTURE)
        assertTrue(still.confirmedAgainst(locked).ae)
        assertFalse(still.copy(iso = 150).confirmedAgainst(locked).ae)
        assertFalse(still.copy(exposureTimeNs = 20_000_000).confirmedAgainst(locked).ae)
        assertFalse(still.copy(aeRequested = false).confirmedAgainst(locked).ae)
        assertFalse(still.copy(iso = null).confirmedAgainst(locked.copy(iso = null)).ae)
        assertFalse(still.confirmedAgainst(null).ae)
        // Il paragone vale solo con un'anteprima davvero bloccata.
        assertFalse(still.confirmedAgainst(locked.copy(aeState = CaptureResult.CONTROL_AE_STATE_CONVERGED)).ae)
    }

    @Test fun satisfies_guardaSoloCioCheSiVoleva() {
        val soloAe = LockReading(aeRequested = true, aeState = aeLocked)
        assertTrue(soloAe.satisfies(LockSupport(ae = true, awb = false)))
        assertFalse(soloAe.satisfies(LockSupport(ae = true, awb = true)))
        assertFalse(null.satisfies(LockSupport(ae = true)))
        // Senza lettura non c'è conferma, anche se non si voleva nulla.
        assertFalse(null.satisfies(LockSupport()))
        assertTrue(LockReading().satisfies(LockSupport()))
    }

    @Test fun chooseReading_preferisceLoScatto() {
        val still = LockReading(aeRequested = true, aeState = aeLocked)
        val preview = LockReading(awbRequested = true, awbState = awbLocked)
        assertEquals(still to ReadingSource.STILL, chooseReading(still, preview))
        assertEquals(preview to ReadingSource.PREVIEW, chooseReading(null, preview))
        assertEquals(null to ReadingSource.NONE, chooseReading(null, null))
        assertNull(chooseReading(null, null).first)
    }

    @Test fun ramo() {
        assertEquals(LockBranch.LOCKED, branchOf(ExposureLock(true, true)))
        assertEquals(LockBranch.PARTIAL, branchOf(ExposureLock(true, false)))
        assertEquals(LockBranch.PARTIAL, branchOf(ExposureLock(false, true)))
        assertEquals(LockBranch.NORMALIZATION, branchOf(ExposureLock(false, false)))
    }
}
