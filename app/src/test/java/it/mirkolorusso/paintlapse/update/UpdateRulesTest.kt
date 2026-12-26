package it.mirkolorusso.paintlapse.update

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRulesTest {
    private val h = 3_600_000L
    private fun rec(o: UpdateOutcome, e: UpdateError? = null, vc: Long? = null, at: Long = 0) =
        UpdateRecord(outcome = o, error = e, versionCode = vc, at = at)

    @Test fun workerRiprovaSoloErroriRiprovabiliEFinoAlLimite() {
        val rete = UpdateState.Failed(UpdateError.NETWORK, null)
        assertEquals(WorkerDecision.RETRY, workerDecision(rete, 0))
        assertEquals(WorkerDecision.RETRY, workerDecision(rete, 1))
        assertEquals(WorkerDecision.SUCCESS, workerDecision(rete, 2))
        assertEquals(WorkerDecision.RETRY, workerDecision(UpdateState.Failed(UpdateError.TIMEOUT, 3), 0))
    }

    @Test fun workerNonRiprovaGliAltriEsiti() {
        for (e in UpdateError.entries.filter { !it.retryable }) {
            assertEquals(e.name, WorkerDecision.SUCCESS, workerDecision(UpdateState.Failed(e, 3), 0))
        }
        assertEquals(WorkerDecision.SUCCESS, workerDecision(UpdateState.UpToDate, 0))
        assertEquals(WorkerDecision.SUCCESS, workerDecision(UpdateState.Scheduled(3), 0))
    }

    @Test fun workerConGiroInCorsoRiprovaMaConLimite() {
        for (s in listOf(UpdateState.Checking, UpdateState.Downloading(10), UpdateState.Installing)) {
            assertEquals(WorkerDecision.RETRY, workerDecision(s, 0))
            assertEquals(WorkerDecision.RETRY, workerDecision(s, 1))
            assertEquals(WorkerDecision.SUCCESS, workerDecision(s, 2))
        }
    }

    @Test fun statiTransitoriSonoOccupatoENonSiRegistrano() {
        val prev = UpdateRecord()
        for (s in listOf(UpdateState.Checking, UpdateState.Downloading(10), UpdateState.Installing)) {
            assertTrue(isBusy(s)); assertNull(recordFor(s, 1, prev))
        }
        assertNull(recordFor(UpdateState.Idle, 1, prev))
        assertNull(recordFor(UpdateState.Disabled, 1, prev))
        assertFalse(isBusy(UpdateState.UpToDate))
    }

    @Test fun esitiSiRegistranoConVersioneEIstante() {
        val prev = UpdateRecord(dismissedKey = "x", lastLaunchedVersion = 2, versionCode = 5)
        assertEquals(
            UpdateRecord(UpdateOutcome.FAILED, UpdateError.HASH_MISMATCH, 3, 100, "x", 2),
            recordFor(UpdateState.Failed(UpdateError.HASH_MISMATCH, 3), 100, prev),
        )
        assertEquals(UpdateOutcome.SCHEDULED, recordFor(UpdateState.Scheduled(3), 100, prev)!!.outcome)
        assertEquals(UpdateOutcome.READY_TO_INSTALL, recordFor(UpdateState.ReadyToInstall(3), 100, prev)!!.outcome)
        assertEquals(null, recordFor(UpdateState.UpToDate, 100, prev)!!.versionCode)
        // Installed conserva la versione dell'esito precedente (l'esito tardivo non la conosce).
        assertEquals(5L, recordFor(UpdateState.Installed, 100, prev)!!.versionCode)
        assertEquals(UpdateOutcome.NEEDS_PERMISSION, recordFor(UpdateState.NeedsPermission, 100, prev)!!.outcome)
        assertEquals(
            3L, recordFor(UpdateState.NeedsUserAction(Intent(), 3), 100, prev)!!.versionCode,
        )
    }

    @Test fun esitoTardivoDiUnaDifferitaEreditaLaVersioneEVieneSaltato() {
        val programmata = rec(UpdateOutcome.SCHEDULED, vc = 3, at = 0)
        // BLOCKED (Auto Blocker riattivato) arriva senza versione: il record la prende dalla «programmata».
        val fallita = recordFor(UpdateState.Failed(UpdateError.BLOCKED, null), 100, programmata)!!
        assertEquals(UpdateOutcome.FAILED, fallita.outcome)
        assertEquals(3L, fallita.versionCode)
        assertEquals("l'avvio non la riscarica", 3L, skipVersion(fallita, 2))
        assertEquals(3L, recordFor(UpdateState.NeedsUserAction(Intent(), null), 100, programmata)!!.versionCode)
        // Senza una «programmata» alle spalle la versione resta sconosciuta; se la conosce, vince la sua.
        assertNull(recordFor(UpdateState.Failed(UpdateError.BLOCKED, null), 100, rec(UpdateOutcome.UP_TO_DATE))!!.versionCode)
        assertEquals(4L, recordFor(UpdateState.Failed(UpdateError.BLOCKED, 4), 100, programmata)!!.versionCode)
    }

    @Test fun controlliAutomaticiNonRiscaricanoUnaInstallazioneInAttesa() {
        for (o in listOf(UpdateOutcome.SCHEDULED, UpdateOutcome.READY_TO_INSTALL, UpdateOutcome.NEEDS_USER_ACTION)) {
            assertFalse(o.name, shouldAutoCheck(rec(o, vc = 3, at = 0), 2, 23 * h))
            assertTrue(o.name, shouldAutoCheck(rec(o, vc = 3, at = 0), 2, 25 * h))
            assertTrue("già installata", shouldAutoCheck(rec(o, vc = 3, at = 0), 3, 1 * h))
        }
        assertTrue(shouldAutoCheck(rec(UpdateOutcome.NONE), 1, 0))
        assertTrue(shouldAutoCheck(rec(UpdateOutcome.FAILED, UpdateError.NETWORK), 1, 0))
        assertTrue(shouldAutoCheck(rec(UpdateOutcome.NEEDS_PERMISSION, at = 5), 1, 6))
    }

    @Test fun workerInstallaDaSoloIlPrimoAggiornamento() {
        val pronta = rec(UpdateOutcome.READY_TO_INSTALL, vc = 3, at = 0)
        assertFalse("all'avvio no", shouldAutoCheck(pronta, 2, 1 * h))
        assertTrue("il worker sì", shouldAutoCheck(pronta, 2, 1 * h, fromWorker = true))
        assertFalse("già programmata: nemmeno il worker", shouldAutoCheck(rec(UpdateOutcome.SCHEDULED, vc = 3), 2, 1 * h, fromWorker = true))
        assertFalse("in attesa di conferma: nemmeno il worker", shouldAutoCheck(rec(UpdateOutcome.NEEDS_USER_ACTION, vc = 3), 2, 1 * h, fromWorker = true))
    }

    @Test fun versioneGiaFallitaNonRiprovabileSiSalta() {
        assertEquals(3L, skipVersion(rec(UpdateOutcome.FAILED, UpdateError.HASH_MISMATCH, 3), 2))
        assertEquals(3L, skipVersion(rec(UpdateOutcome.FAILED, UpdateError.ABORTED, 3), 2))
        assertNull("riprovabile", skipVersion(rec(UpdateOutcome.FAILED, UpdateError.NETWORK, 3), 2))
        assertNull("senza versione", skipVersion(rec(UpdateOutcome.FAILED, UpdateError.MANIFEST_INVALID, null), 2))
        assertNull("già installata", skipVersion(rec(UpdateOutcome.FAILED, UpdateError.HASH_MISMATCH, 3), 3))
        assertNull("non è un fallimento", skipVersion(rec(UpdateOutcome.SCHEDULED, null, 3), 2))
    }

    @Test fun bannerChiusoRiappareSoloSeCambiaEsito() {
        val a = rec(UpdateOutcome.FAILED, UpdateError.STORAGE, 3)
        assertFalse(isDismissed(a))
        val chiuso = a.copy(dismissedKey = dismissKey(a))
        assertTrue(isDismissed(chiuso))
        assertTrue("stesso esito, istante diverso", isDismissed(chiuso.copy(at = 99)))
        assertFalse("altro errore", isDismissed(chiuso.copy(error = UpdateError.BLOCKED)))
        assertFalse("altra versione", isDismissed(chiuso.copy(versionCode = 4)))
        assertFalse("altro esito", isDismissed(chiuso.copy(outcome = UpdateOutcome.SCHEDULED)))
    }

    @Test fun avvisoAggiornataUnaVolta() {
        assertFalse("primo avvio in assoluto", updatedNotice(UpdateRecord(lastLaunchedVersion = 0), 3))
        assertTrue(updatedNotice(UpdateRecord(lastLaunchedVersion = 2), 3))
        assertFalse("già vista", updatedNotice(UpdateRecord(lastLaunchedVersion = 3), 3))
    }

    @Test fun esitoStaleSeVersioneGiaInstallata() {
        assertTrue(isStale(rec(UpdateOutcome.SCHEDULED, vc = 3), 3))
        assertFalse(isStale(rec(UpdateOutcome.SCHEDULED, vc = 4), 3))
        assertFalse(isStale(rec(UpdateOutcome.UP_TO_DATE), 3))
    }

    @Test fun controlloFallitoNonNascondeUnAggiornamentoPronto() {
        for (o in listOf(UpdateOutcome.SCHEDULED, UpdateOutcome.READY_TO_INSTALL, UpdateOutcome.NEEDS_USER_ACTION)) {
            for (e in listOf(UpdateError.NETWORK, UpdateError.UNAVAILABLE)) {
                val dopo = recordFor(UpdateState.Failed(e, null), 30 * h, rec(o, vc = 3, at = 5))!!
                assertEquals("$o dopo $e", o, dopo.outcome)
                assertEquals(3L, dopo.versionCode)
                assertEquals("un controllo fallito non rimanda il prossimo", 5L, dopo.at)
            }
        }
    }

    @Test fun installazioneSenzaEsitoRestaProntaMaNonPiuProgrammata() {
        // Dopo il TIMEOUT la sessione programmata non c'è più: «si installa da solo quando esci» sarebbe falso, e bloccherebbe il worker.
        val dopo = recordFor(UpdateState.Failed(UpdateError.TIMEOUT, 3), 100, rec(UpdateOutcome.SCHEDULED, vc = 3))!!
        assertEquals(UpdateOutcome.READY_TO_INSTALL, dopo.outcome)
        assertEquals(3L, dopo.versionCode)
    }

    @Test fun senzaNienteDiProntoLErroreDiReteSiRegistra() {
        val dopo = recordFor(UpdateState.Failed(UpdateError.NETWORK, null), 100, rec(UpdateOutcome.UP_TO_DATE))!!
        assertEquals(UpdateOutcome.FAILED, dopo.outcome)
        assertEquals(UpdateError.NETWORK, dopo.error)
    }

    @Test fun unErroreVeroSostituisceQuelloPronto() {
        for (e in UpdateError.entries.filter { !it.retryable }) {
            assertEquals(e.name, UpdateOutcome.FAILED, recordFor(UpdateState.Failed(e, 3), 100, rec(UpdateOutcome.SCHEDULED, vc = 3))!!.outcome)
        }
    }

    @Test fun aggiornamentoOrmaiInstallatoNonRestaPronto() {
        val dopo = recordFor(UpdateState.Failed(UpdateError.NETWORK, null), 100, rec(UpdateOutcome.SCHEDULED, vc = 3), installedVersionCode = 3)!!
        assertEquals(UpdateOutcome.FAILED, dopo.outcome)
    }

    @Test fun unControlloAVuotoNonRiapreUnBannerChiuso() {
        val pronta = rec(UpdateOutcome.SCHEDULED, vc = 3)
        val chiusa = pronta.copy(dismissedKey = dismissKey(pronta))
        assertTrue(isDismissed(recordFor(UpdateState.Failed(UpdateError.NETWORK, null), 100, chiusa)!!))
    }
}
