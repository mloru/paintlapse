package it.mirkolorusso.paintlapse.update

import android.content.pm.PackageInstaller

/** Identità di un APK (o dell'app installata): ciò che confrontiamo prima di installare. */
data class ApkIdentity(
    val packageName: String,
    val versionCode: Long,
    /** SHA-256 dei certificati di firma, in esadecimale minuscolo. */
    val signerSha256: Set<String>,
)

/** C'è una versione più recente di quella installata? */
fun isUpdateAvailable(installedVersionCode: Long, manifestVersionCode: Long): Boolean =
    manifestVersionCode > installedVersionCode

/**
 * Confronta l'APK scaricato con l'app installata e con il manifest.
 * Restituisce il motivo del rifiuto, o `null` se va bene. Funzione pura: facile da testare.
 */
fun apkMismatch(candidate: ApkIdentity, installed: ApkIdentity, manifestVersionCode: Long): String? = when {
    candidate.packageName != installed.packageName ->
        "pacchetto diverso: ${candidate.packageName} invece di ${installed.packageName}"
    candidate.versionCode != manifestVersionCode ->
        "versionCode dell'APK (${candidate.versionCode}) diverso dal manifest ($manifestVersionCode)"
    candidate.versionCode <= installed.versionCode ->
        "versionCode non maggiore dell'installato (${candidate.versionCode} <= ${installed.versionCode})"
    candidate.signerSha256.isEmpty() -> "APK non firmato"
    candidate.signerSha256 != installed.signerSha256 -> "firma diversa da quella dell'app installata"
    else -> null
}

/** Traduce lo stato `STATUS_*` del PackageInstaller (non successo, non «serve conferma») in un errore. */
fun errorForInstallStatus(status: Int): UpdateError = when (status) {
    PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateError.ABORTED
    PackageInstaller.STATUS_FAILURE_BLOCKED -> UpdateError.BLOCKED
    PackageInstaller.STATUS_FAILURE_CONFLICT -> UpdateError.CONFLICT
    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> UpdateError.INCOMPATIBLE
    PackageInstaller.STATUS_FAILURE_INVALID -> UpdateError.APK_INVALID
    PackageInstaller.STATUS_FAILURE_STORAGE -> UpdateError.STORAGE
    PackageInstaller.STATUS_FAILURE_TIMEOUT -> UpdateError.TIMEOUT
    else -> UpdateError.INSTALL_FAILED // STATUS_FAILURE e codici futuri
}
