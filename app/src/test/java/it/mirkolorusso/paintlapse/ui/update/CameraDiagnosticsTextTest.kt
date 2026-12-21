package it.mirkolorusso.paintlapse.ui.update

import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.camera.CameraDiagnostics
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraDiagnosticsTextTest {
    private fun line(d: CameraDiagnostics) = cameraDiagnosticsLine(d) { "data-$it" }

    @Test fun maiUsata() {
        assertEquals(UpdateMessage(R.string.camera_diag_mai), line(CameraDiagnostics()))
    }

    @Test fun dichiaraIlBloccoMaNessunoScatto() {
        val m = line(CameraDiagnostics(hardwareLevel = "FULL", aeLockAvailable = true, awbLockAvailable = false))
        assertEquals(R.string.camera_diag_stato, m.text)
        assertEquals(
            listOf<Any>("FULL", ResArg(R.string.camera_diag_disponibile), ResArg(R.string.camera_diag_non_disponibile), ResArg(R.string.camera_diag_nessuno_scatto)),
            m.args,
        )
    }

    @Test fun ultimoScattoConIlRamoGiusto() {
        fun branch(ae: Boolean, awb: Boolean) = line(
            CameraDiagnostics("LIMITED", ae, awb, lastShotAt = 5, lastAeLocked = ae, lastAwbLocked = awb),
        ).args.last()
        assertEquals(ResArg(R.string.camera_diag_ultimo_bloccato), branch(true, true))
        assertEquals(ResArg(R.string.camera_diag_ultimo_parziale), branch(true, false))
        assertEquals(ResArg(R.string.camera_diag_ultimo_normalizzazione), branch(false, false))
    }

    @Test fun conScattoLaDataEntraNegliArgomenti() {
        val m = line(CameraDiagnostics("LIMITED", false, false, lastShotAt = 42))
        assertEquals(R.string.camera_diag_stato_data, m.text)
        assertEquals("data-42", m.args[3])
    }

    @Test fun caratteristicheMaiOsservateSonoNonDisponibili() {
        val m = line(CameraDiagnostics(hardwareLevel = "LEGACY"))
        assertEquals(ResArg(R.string.camera_diag_non_disponibile), m.args[1])
    }
}
