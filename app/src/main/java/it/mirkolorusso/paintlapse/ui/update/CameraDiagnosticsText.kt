package it.mirkolorusso.paintlapse.ui.update

import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.camera.CameraDiagnostics
import it.mirkolorusso.paintlapse.photo.ExposureLock
import it.mirkolorusso.paintlapse.photo.LockBranch
import it.mirkolorusso.paintlapse.photo.branchOf

/**
 * La riga di diagnostica della fotocamera in fondo alla schermata «Aggiornamenti»: cosa dichiara la fotocamera e quale ramo
 * ha usato l'ultimo scatto. Serve a chi sviluppa (sull'A25 non si può provare prima della consegna). Funzione pura:
 * riusa [UpdateMessage] (risorsa + argomenti) e la data arriva già formattata da [formatDate].
 */
fun cameraDiagnosticsLine(d: CameraDiagnostics, formatDate: (Long) -> String): UpdateMessage {
    val level = d.hardwareLevel ?: return UpdateMessage(R.string.camera_diag_mai)
    val last = if (d.lastShotAt <= 0) {
        ResArg(R.string.camera_diag_nessuno_scatto)
    } else {
        ResArg(
            when (branchOf(ExposureLock(d.lastAeLocked, d.lastAwbLocked))) {
                LockBranch.LOCKED -> R.string.camera_diag_ultimo_bloccato
                LockBranch.PARTIAL -> R.string.camera_diag_ultimo_parziale
                LockBranch.NORMALIZATION -> R.string.camera_diag_ultimo_normalizzazione
            },
        )
    }
    return UpdateMessage(
        text = if (d.lastShotAt <= 0) R.string.camera_diag_stato else R.string.camera_diag_stato_data,
        args = buildList {
            add(level)
            add(availability(d.aeLockAvailable))
            add(availability(d.awbLockAvailable))
            if (d.lastShotAt > 0) add(formatDate(d.lastShotAt))
            add(last)
        },
    )
}

private fun availability(available: Boolean?) =
    ResArg(if (available == true) R.string.camera_diag_disponibile else R.string.camera_diag_non_disponibile)
