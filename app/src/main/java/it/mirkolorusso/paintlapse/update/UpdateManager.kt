package it.mirkolorusso.paintlapse.update

import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull

private const val INSTALL_RESULT_TIMEOUT_MS = 120_000L

/**
 * Orchestra l'aggiornamento: manifest → confronto versione → permesso → download + SHA-256 →
 * controllo APK (pacchetto, versione, firma) → installazione. Indipendente da chi la chiama:
 * attività di prova (04), avvio dell'app e worker (05). Nessun retry qui.
 */
class UpdateManager(
    private val manifestUrl: String,
    private val workDir: File,
    private val downloader: Downloader,
    private val inspector: ApkInspector,
    private val installer: UpdateInstaller,
) {
    private val _state = MutableStateFlow<UpdateState>(if (manifestUrl.isBlank()) UpdateState.Disabled else UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    // Un solo giro alla volta: se ne parte un altro mentre uno è in corso, restituisce lo stato corrente.
    private val running = Mutex()
    private var pendingResult: CompletableDeferred<UpdateState>? = null
    private var pendingVersionCode: Long? = null

    /**
     * Esegue un giro completo. Restituisce lo stato finale **di questo giro**: `UpToDate`, `NeedsPermission`,
     * `NeedsUserAction` (l'intent va lanciato da un'attività), `Failed`, `Installed`.
     * Dopo `NeedsUserAction` l'esito definitivo arriva solo tramite [state].
     */
    suspend fun checkAndInstall(): UpdateState {
        if (manifestUrl.isBlank()) return UpdateState.Disabled
        if (!running.tryLock()) return _state.value
        var manifestCode: Long? = null
        try {
            _state.value = UpdateState.Checking
            clearWorkDir()
            val manifest = parseManifest(downloader.fetchText(manifestUrl), manifestUrl)
            manifestCode = manifest.versionCode
            val installed = inspector.installed()
            Log.i(UPDATE_TAG, "installata=${installed.versionCode} manifest=${manifest.versionCode}")
            if (!isUpdateAvailable(installed.versionCode, manifest.versionCode)) return finish(UpdateState.UpToDate)
            if (!installer.canRequestInstalls()) {
                Log.i(UPDATE_TAG, "permesso «installa app sconosciute» non concesso")
                return finish(UpdateState.NeedsPermission)
            }

            _state.value = UpdateState.Downloading(0)
            val part = File(workDir, "paintlapse-${manifest.versionCode}.apk.part")
            val sha = downloader.downloadApk(manifest.apkUrl, part) { _state.value = UpdateState.Downloading(it) }
            if (sha != manifest.sha256) {
                part.delete()
                throw UpdateException(UpdateError.HASH_MISMATCH, "sha256 calcolato $sha, atteso ${manifest.sha256}")
            }
            val apk = File(workDir, "paintlapse-${manifest.versionCode}.apk")
            if (!part.renameTo(apk)) throw UpdateException(UpdateError.STORAGE, "rinomina del file scaricato fallita")

            val candidate = inspector.inspect(apk)
                ?: throw UpdateException(UpdateError.APK_INVALID, "il file scaricato non è un APK leggibile")
            apkMismatch(candidate, installed, manifest.versionCode)?.let {
                apk.delete()
                throw UpdateException(UpdateError.APK_INVALID, it)
            }

            _state.value = UpdateState.Installing
            val result = CompletableDeferred<UpdateState>()
            pendingResult = result
            pendingVersionCode = manifest.versionCode
            installer.commit(apk)
            val outcome = withTimeoutOrNull(INSTALL_RESULT_TIMEOUT_MS) { result.await() }
                ?: UpdateState.Failed(UpdateError.INSTALL_FAILED, manifest.versionCode).also {
                    Log.w(UPDATE_TAG, "nessun esito dal sistema entro ${INSTALL_RESULT_TIMEOUT_MS / 1000} s")
                }
            return finish(outcome)
        } catch (e: CancellationException) {
            if (_state.value !is UpdateState.Installing) _state.value = UpdateState.Idle
            throw e
        } catch (e: UpdateException) {
            Log.w(UPDATE_TAG, "fallito: ${e.error} — ${e.message}")
            return finish(UpdateState.Failed(e.error, manifestCode))
        } catch (e: ManifestInvalidException) {
            Log.w(UPDATE_TAG, "manifest non valido: ${e.message}")
            return finish(UpdateState.Failed(UpdateError.MANIFEST_INVALID, null))
        } catch (e: Exception) {
            Log.e(UPDATE_TAG, "errore imprevisto", e)
            return finish(UpdateState.Failed(UpdateError.INSTALL_FAILED, manifestCode))
        } finally {
            pendingResult = null
            running.unlock()
        }
    }

    /** Chiamata da [InstallResultReceiver]: aggiorna lo stato e sblocca [checkAndInstall] se è in attesa. */
    fun onInstallResult(status: Int, confirmIntent: Intent?) {
        val new = when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                if (confirmIntent != null) UpdateState.NeedsUserAction(confirmIntent)
                else UpdateState.Failed(UpdateError.INSTALL_FAILED, pendingVersionCode)
            PackageInstaller.STATUS_SUCCESS -> UpdateState.Installed
            else -> UpdateState.Failed(errorForInstallStatus(status), pendingVersionCode)
        }
        _state.value = new
        pendingResult?.complete(new)
    }

    private fun finish(s: UpdateState): UpdateState {
        _state.value = s
        return s
    }

    private fun clearWorkDir() {
        workDir.deleteRecursively()
        workDir.mkdirs()
    }
}
