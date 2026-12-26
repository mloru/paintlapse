package it.mirkolorusso.paintlapse.update

import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val PACKAGE = "it.mirkolorusso.paintlapse"

class UpdateManagerTest {
    @get:Rule val folder = TemporaryFolder()

    private val source = FakeSource()
    private val installer = FakeInstaller()
    private val workDir get() = File(folder.root, "update")
    private var installed = 1L

    private fun manager() = UpdateManager("https://example.org/update.json", workDir, source, object : ApkReader {
        override fun installed() = ApkIdentity(PACKAGE, installed, setOf("firma"))
        override fun inspect(apk: File) = ApkIdentity(PACKAGE, source.version, setOf("firma"))
    }, installer)

    private fun round(timing: InstallTiming = InstallTiming.WHEN_APP_CLOSED) = runBlocking { manager().checkAndInstall({ timing }) }

    @Test fun aggiornamentoGiaScaricatoNonSiRiscarica() {
        assertEquals(UpdateState.Scheduled(2), round())
        assertEquals(UpdateState.Scheduled(2), round())
        assertEquals(1, source.downloads)
        assertEquals("si installa comunque quello giusto", listOf("apk 2", "apk 2"), installer.contents)
    }

    @Test fun fileRovinatoSiRiscarica() {
        round()
        workDir.listFiles()!!.single().writeText("rovinato")
        assertEquals(UpdateState.Scheduled(2), round())
        assertEquals(2, source.downloads)
        assertEquals("apk 2", installer.contents.last())
    }

    @Test fun versionePiuNuovaSiScaricaEQuellaVecchiaSparisce() {
        round()
        source.version = 3
        assertEquals(UpdateState.Scheduled(3), round())
        assertEquals("apk 3", installer.contents.last())
        assertEquals(listOf("paintlapse-3.apk"), workDir.list()!!.toList())
    }

    @Test fun aggiornataNonLasciaFileInGiro() {
        round()
        installed = 2
        assertEquals(UpdateState.UpToDate, round())
        assertTrue(workDir.list().orEmpty().isEmpty())
    }

    @Test fun controlloFallitoNonButtaQuelloGiaScaricato() {
        round()
        source.offline = true
        assertEquals(UpdateState.Failed(UpdateError.NETWORK, null), round())
        source.offline = false
        round()
        assertEquals(1, source.downloads)
    }

    @Test fun laVersioneNuovaSiAnnunciaPrimaDellEsito() {
        val eventi = mutableListOf<String>()
        val m = UpdateManager("https://example.org/update.json", workDir, source, object : ApkReader {
            override fun installed() = ApkIdentity(PACKAGE, installed, setOf("firma"))
            override fun inspect(apk: File) = ApkIdentity(PACKAGE, source.version, setOf("firma"))
        }, installer, onOutcome = { eventi += it.toString() }, onNewVersion = { eventi += it.versionName })
        runBlocking { m.checkAndInstall({ InstallTiming.WHEN_APP_CLOSED }) }
        assertEquals(listOf("1.2", UpdateState.Scheduled(2).toString()), eventi)
        installed = 2
        runBlocking { m.checkAndInstall({ InstallTiming.WHEN_APP_CLOSED }) }
        assertEquals("già aggiornata: niente da annunciare", listOf("1.2", UpdateState.Scheduled(2).toString(), UpdateState.UpToDate.toString()), eventi)
    }

    private class FakeSource : UpdateSource {
        var version = 2L
        var downloads = 0
        var offline = false
        private val apk get() = "apk $version"
        private val sha get() = MessageDigest.getInstance("SHA-256").digest(apk.toByteArray()).toHex()

        override suspend fun fetchText(url: String): String {
            if (offline) throw UpdateException(UpdateError.NETWORK, "senza rete")
            return """{"versionCode":$version,"versionName":"1.$version","apkUrl":"https://example.org/a.apk","sha256":"$sha","notes":"n"}"""
        }

        override suspend fun downloadApk(url: String, dest: File, onProgress: (Int) -> Unit): String {
            downloads++
            dest.writeText(apk)
            return sha
        }
    }

    private class FakeInstaller : ApkInstaller {
        val contents = mutableListOf<String>()
        override fun canRequestInstalls() = true
        override suspend fun commit(apk: File, timing: () -> InstallTiming, onSessionCreated: (Int) -> Unit): CommitResult {
            contents += apk.readText()
            return CommitResult.DEFERRED
        }
    }
}
