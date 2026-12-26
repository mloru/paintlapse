package it.mirkolorusso.paintlapse.ui.update

import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.update.OfferedVersion
import it.mirkolorusso.paintlapse.update.UpdateError
import it.mirkolorusso.paintlapse.update.UpdateOutcome
import it.mirkolorusso.paintlapse.update.UpdateRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateMessagesTest {
    private fun failed(e: UpdateError, vc: Long? = 3) = UpdateRecord(UpdateOutcome.FAILED, e, vc, at = 1)
    private fun msg(r: UpdateRecord, samsung: Boolean = false, installed: Long = 2) = updateMessage(r, installed, samsung)

    @Test fun ognunoDegliErroriHaUnTestoEUnaAzioneCoerente() {
        for (e in UpdateError.entries) {
            val m = msg(failed(e))
            assertNotEquals(e.name, 0, m.text)
            // Senza banner solo gli errori riprovabili (ci pensa il worker).
            assertEquals(e.name, !e.retryable, m.showInBanner)
        }
    }

    @Test fun permessoMandaAlleImpostazioni() {
        val m = msg(UpdateRecord(UpdateOutcome.NEEDS_PERMISSION))
        assertEquals(R.string.update_serve_permesso, m.text)
        assertEquals(UpdateAction.OPEN_SETTINGS, m.action)
        assertTrue(m.showInBanner)
    }

    @Test fun pronteEAnnullataOffronoInstallaOra() {
        for (r in listOf(
            UpdateRecord(UpdateOutcome.READY_TO_INSTALL, versionCode = 3),
            UpdateRecord(UpdateOutcome.NEEDS_USER_ACTION, versionCode = 3),
            failed(UpdateError.ABORTED),
        )) {
            val m = msg(r)
            assertEquals(R.string.update_pronta, m.text)
            assertEquals(UpdateAction.INSTALL_NOW, m.action)
            assertTrue(m.showInBanner)
        }
    }

    @Test fun programmataSiPuoInstallareSubito() {
        val m = msg(UpdateRecord(UpdateOutcome.SCHEDULED, versionCode = 3))
        assertEquals(R.string.update_programmata, m.text)
        assertEquals(UpdateAction.INSTALL_NOW, m.action)
        assertTrue(m.showInBanner)
    }

    @Test fun bloccatoSamsungHaIlTestoDiAutoBlocker() {
        assertEquals(R.string.update_bloccata_samsung, msg(failed(UpdateError.BLOCKED), samsung = true).text)
        assertEquals(R.string.update_bloccata, msg(failed(UpdateError.BLOCKED), samsung = false).text)
        assertEquals(UpdateAction.RETRY, msg(failed(UpdateError.BLOCKED), samsung = true).action)
    }

    @Test fun spazioPienoOffreRiprova() {
        val m = msg(failed(UpdateError.STORAGE))
        assertEquals(R.string.update_spazio, m.text)
        assertEquals(UpdateAction.RETRY, m.action)
    }

    @Test fun reteETimeoutNonHannoBannerMaIlTestoCeNellaSchermata() {
        for (e in listOf(UpdateError.NETWORK, UpdateError.TIMEOUT)) {
            val m = msg(failed(e, null))
            assertEquals(R.string.update_riprovera, m.text)
            assertFalse(m.showInBanner)
            assertNull(m.action)
        }
    }

    @Test fun fileMancanteOnlineNonDaLaColpaAllaRete() {
        val m = msg(failed(UpdateError.UNAVAILABLE, null))
        assertEquals(R.string.update_non_disponibile, m.text)
        assertFalse(m.showInBanner)
    }

    @Test fun erroriGenericiDiconoACheChiRivolgersiConIlCodice() {
        val m = msg(failed(UpdateError.HASH_MISMATCH))
        assertEquals(R.string.update_errore_generico, m.text)
        assertEquals(listOf(ResArg(R.string.update_contatto), "HASH_MISMATCH"), m.args)
        assertNull(m.action)
    }

    @Test fun esitoSuperatoDallaVersioneInstallataNonMostraNulla() {
        val m = msg(UpdateRecord(UpdateOutcome.SCHEDULED, versionCode = 3), installed = 3)
        assertEquals(R.string.update_aggiornata, m.text)
        assertFalse(m.showInBanner)
        assertFalse(msg(failed(UpdateError.HASH_MISMATCH, 3), installed = 4).showInBanner)
    }

    @Test fun esitiNeutriSenzaBanner() {
        for (o in listOf(UpdateOutcome.NONE, UpdateOutcome.UP_TO_DATE, UpdateOutcome.INSTALLED)) {
            val m = msg(UpdateRecord(o))
            assertNotEquals(0, m.text)
            assertFalse(o.name, m.showInBanner)
        }
    }

    private fun pronta(o: UpdateOutcome = UpdateOutcome.SCHEDULED, code: Long? = 3, error: UpdateError? = null) =
        UpdateRecord(o, error, code, offered = OfferedVersion(3, "1.6.0", ""))
    private val conNome = listOf(ResArg(R.string.update_nome_versione, listOf("1.6.0")))
    private val senzaNome = listOf(ResArg(R.string.update_nome_generico))

    @Test fun lAggiornamentoProntoDiceQualeVersioneE() {
        for (o in listOf(UpdateOutcome.SCHEDULED, UpdateOutcome.READY_TO_INSTALL, UpdateOutcome.NEEDS_USER_ACTION)) assertEquals(conNome, msg(pronta(o)).args)
        assertEquals("il permesso mancante non registra la versione", conNome, msg(pronta(UpdateOutcome.NEEDS_PERMISSION, null)).args)
        assertEquals("nome sconosciuto", senzaNome, msg(UpdateRecord(UpdateOutcome.SCHEDULED, versionCode = 3)).args)
        assertEquals("il nome è di un'altra versione", senzaNome, msg(pronta(code = 4)).args)
    }

    @Test fun conUnAggiornamentoProntoNonSiOffreControllaOra() {
        assertFalse(msg(pronta()).offersCheck)
        assertFalse(msg(failed(UpdateError.ABORTED)).offersCheck)
        assertTrue(msg(UpdateRecord(UpdateOutcome.UP_TO_DATE)).offersCheck)
        assertTrue(msg(failed(UpdateError.NETWORK)).offersCheck)
        assertTrue("già installata", msg(pronta(), installed = 3).offersCheck)
    }

    @Test fun prontaMaTentativoAVuotoLoDiceELasciaInstallaOra() {
        val m = msg(pronta(error = UpdateError.NETWORK))
        assertEquals(R.string.update_pronta_non_ora, m.text)
        assertEquals(UpdateAction.INSTALL_NOW, m.action)
    }
}
