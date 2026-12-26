package it.mirkolorusso.paintlapse.update

import android.content.pm.PackageInstaller
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyTest {
    private val installed = ApkIdentity("it.x", 1, setOf("aa"))
    private fun apk(pkg: String = "it.x", code: Long = 2, signers: Set<String> = setOf("aa")) = ApkIdentity(pkg, code, signers)

    @Test fun aggiornamentoDisponibileSoloSePiuRecente() {
        assertTrue(isUpdateAvailable(1, 2))
        assertFalse(isUpdateAvailable(2, 2))
        assertFalse(isUpdateAvailable(3, 2))
    }

    @Test fun apkCorrettoPassa() = assertNull(apkMismatch(apk(), installed, 2))

    @Test fun apkRifiutato() {
        assertNotNull("pacchetto", apkMismatch(apk(pkg = "it.y"), installed, 2))
        assertNotNull("versione ≠ manifest", apkMismatch(apk(code = 5), installed, 2))
        assertNotNull("versione = installata", apkMismatch(apk(code = 1), installed, 1))
        assertNotNull("versione < installata", apkMismatch(apk(code = 1), installed.copy(versionCode = 4), 1))
        assertNotNull("firma diversa", apkMismatch(apk(signers = setOf("bb")), installed, 2))
        assertNotNull("firma aggiuntiva", apkMismatch(apk(signers = setOf("aa", "bb")), installed, 2))
        assertNotNull("non firmato", apkMismatch(apk(signers = emptySet()), installed.copy(signerSha256 = emptySet()), 2))
    }

    @Test fun statusInstallerMappati() {
        assertEquals(UpdateError.ABORTED, errorForInstallStatus(PackageInstaller.STATUS_FAILURE_ABORTED))
        assertEquals(UpdateError.BLOCKED, errorForInstallStatus(PackageInstaller.STATUS_FAILURE_BLOCKED))
        assertEquals(UpdateError.CONFLICT, errorForInstallStatus(PackageInstaller.STATUS_FAILURE_CONFLICT))
        assertEquals(UpdateError.INCOMPATIBLE, errorForInstallStatus(PackageInstaller.STATUS_FAILURE_INCOMPATIBLE))
        assertEquals(UpdateError.APK_INVALID, errorForInstallStatus(PackageInstaller.STATUS_FAILURE_INVALID))
        assertEquals(UpdateError.STORAGE, errorForInstallStatus(PackageInstaller.STATUS_FAILURE_STORAGE))
        assertEquals(UpdateError.INSTALL_FAILED, errorForInstallStatus(PackageInstaller.STATUS_FAILURE))
        assertEquals(UpdateError.TIMEOUT, errorForInstallStatus(PackageInstaller.STATUS_FAILURE_TIMEOUT))
        assertEquals(UpdateError.INSTALL_FAILED, errorForInstallStatus(9999))
    }

    @Test fun soloReteFileMancanteETimeoutSonoRiprovabili() {
        assertEquals(listOf(UpdateError.NETWORK, UpdateError.UNAVAILABLE, UpdateError.TIMEOUT), UpdateError.entries.filter { it.retryable })
    }
}
