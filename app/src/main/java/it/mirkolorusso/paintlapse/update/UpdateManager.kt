package it.mirkolorusso.paintlapse.update

import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val INSTALL_RESULT_TIMEOUT_MS = 120_000L

/**
 * Orchestra l'aggiornamento: manifest → confronto versione → permesso → download + SHA-256 (se non è già scaricato) →
 * controllo APK (pacchetto, versione, firma) → installazione. Indipendente da chi la chiama:
 * attività di prova (04), avvio dell'app e worker (05). Nessun retry qui.
 */
class UpdateManager(
    private val manifestUrl: String,
    private val workDir: File,
    private val downloader: UpdateSource,
    private val inspector: ApkReader,
    private val installer: ApkInstaller,
    /**
     * Chiamata a ogni esito **definitivo** (fine di un giro, o esito tardivo del sistema): è l'unico punto da cui
     * si registra. Non è chiamata per gli stati transitori né quando un altro giro è già in corso.
     */
    private val onOutcome: (UpdateState) -> Unit = {},
    /** Chiamata quando online c'è una versione più nuova, prima di ogni esito che la riguarda. */
    private val onNewVersion: (UpdateManifest) -> Unit = {},
) {
    private val _state = MutableStateFlow<UpdateState>(if (manifestUrl.isBlank()) UpdateState.Disabled else UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    // Un solo giro alla volta: se ne parte un altro mentre uno è in corso, restituisce lo stato corrente.
    private val running = Mutex()
    private val waiter = InstallWaiter()

    /**
     * Esegue un giro completo. Restituisce lo stato finale **di questo giro**: `UpToDate`, `NeedsPermission`,
     * `NeedsUserAction` (l'intent va lanciato da un'attività), `Failed`, `Installed`.
     * Dopo `NeedsUserAction` l'esito definitivo arriva solo tramite [state].
     * [timing] dice quando installare (valutato subito prima del commit); con [InstallTiming.NOW] si attende l'esito, altrimenti si ritorna a
     * installazione programmata (`Scheduled`) o impossibile da programmare (`ReadyToInstall`).
     * [skipVersionCode] (solo trigger automatici): una versione già fallita in modo non riprovabile non si riscarica:
     * se il manifest dice ancora quella, il giro termina in `Idle` senza scaricare.
     * Eccezione: se un altro giro è già in corso restituisce subito lo stato **transitorio** corrente
     * (`Checking`, `Downloading`, `Installing`), che il chiamante deve leggere come «occupato», non come esito.
     */
    suspend fun checkAndInstall(
        timing: () -> InstallTiming = { InstallTiming.NOW },
        skipVersionCode: Long? = null,
    ): UpdateState {
        if (manifestUrl.isBlank()) return UpdateState.Disabled
        if (!running.tryLock()) return _state.value
        var manifestCode: Long? = null
        try {
            _state.value = UpdateState.Checking
            val manifest = parseManifest(downloader.fetchText(manifestUrl), manifestUrl)
            manifestCode = manifest.versionCode
            val installed = inspector.installed()
            Log.i(UPDATE_TAG, "installata=${installed.versionCode} manifest=${manifest.versionCode}")
            if (!isUpdateAvailable(installed.versionCode, manifest.versionCode)) {
                keepOnly(null)
                return finish(UpdateState.UpToDate)
            }
            onNewVersion(manifest)
            if (!installer.canRequestInstalls()) {
                Log.i(UPDATE_TAG, "permesso «installa app sconosciute» non concesso")
                return finish(UpdateState.NeedsPermission)
            }

            if (manifest.versionCode == skipVersionCode) {
                Log.i(UPDATE_TAG, "versione ${manifest.versionCode} già fallita: salto il download")
                _state.value = UpdateState.Idle
                return UpdateState.Idle
            }

            val apk = File(workDir, "paintlapse-${manifest.versionCode}.apk")
            keepOnly(apk)
            if (isDownloaded(apk, manifest.sha256)) Log.i(UPDATE_TAG, "versione ${manifest.versionCode} già scaricata") else download(manifest, apk)

            val candidate = inspector.inspect(apk)
                ?: throw UpdateException(UpdateError.APK_INVALID, "il file scaricato non è un APK leggibile")
            apkMismatch(candidate, installed, manifest.versionCode)?.let {
                apk.delete()
                throw UpdateException(UpdateError.APK_INVALID, it)
            }

            _state.value = UpdateState.Installing
            // Le sessioni vecchie si abbandonano DENTRO commit(), prima di creare quella nuova; l'attesa si registra
            // con l'id della nuova sessione, prima del commit vero e proprio: gli esiti delle vecchie non la toccano.
            var pending: InstallWaiter.Pending? = null
            val commit = installer.commit(apk, timing) { id -> pending = waiter.register(id, manifest.versionCode) }
            when (commit) {
                // L'esito arriverà quando l'app sarà in background, forse in un altro processo: lo applica onInstallResult.
                CommitResult.DEFERRED -> return finish(UpdateState.Scheduled(manifest.versionCode))
                CommitResult.NOT_ALLOWED -> return finish(UpdateState.ReadyToInstall(manifest.versionCode))
                CommitResult.COMMITTED_NOW -> Unit
            }
            val outcome = withTimeoutOrNull(INSTALL_RESULT_TIMEOUT_MS) { pending!!.result.await() }
                ?: UpdateState.Failed(UpdateError.TIMEOUT, manifest.versionCode).also {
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
            waiter.clear()
            running.unlock()
        }
    }

    /**
     * Chiamata da [InstallResultReceiver] (main thread): aggiorna lo stato e sblocca [checkAndInstall] se è in
     * attesa **di quella sessione**. Gli esiti di altre sessioni (vecchie, abbandonate) si ignorano.
     */
    fun onInstallResult(sessionId: Int, status: Int, confirmIntent: Intent?) {
        val versionCode = waiter.current()?.versionCode
        val new = when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                if (confirmIntent != null) UpdateState.NeedsUserAction(confirmIntent, versionCode)
                else UpdateState.Failed(UpdateError.INSTALL_FAILED, versionCode)
            PackageInstaller.STATUS_SUCCESS -> UpdateState.Installed
            else -> UpdateState.Failed(errorForInstallStatus(status), versionCode)
        }
        if (!waiter.deliver(sessionId, new, roundRunning = running.isLocked)) {
            Log.i(UPDATE_TAG, "esito della sessione $sessionId ignorato (non è quella in corso)")
            return
        }
        _state.value = new
        onOutcome(new)
    }

    private fun finish(s: UpdateState): UpdateState {
        _state.value = s
        onOutcome(s)
        return s
    }

    private suspend fun download(manifest: UpdateManifest, apk: File) {
        _state.value = UpdateState.Downloading(0)
        val part = File(workDir, "${apk.name}.part")
        val sha = downloader.downloadApk(manifest.apkUrl, part) { _state.value = UpdateState.Downloading(it) }
        if (sha != manifest.sha256) {
            part.delete()
            throw UpdateException(UpdateError.HASH_MISMATCH, "sha256 calcolato $sha, atteso ${manifest.sha256}")
        }
        if (!part.renameTo(apk)) throw UpdateException(UpdateError.STORAGE, "rinomina del file scaricato fallita")
    }

    /** Il file c'è già, intero e identico a quello pubblicato? L'impronta si ricalcola ogni volta: del solo nome non ci si fida. */
    private suspend fun isDownloaded(apk: File, sha256: String): Boolean = withContext(Dispatchers.IO) {
        try {
            apk.isFile && apk.sha256() == sha256
        } catch (e: IOException) {
            Log.w(UPDATE_TAG, "file già scaricato illeggibile: si riscarica", e)
            false
        }
    }

    /** Toglie versioni vecchie e download a metà, tranne [apk]. */
    private fun keepOnly(apk: File?) {
        workDir.mkdirs()
        workDir.listFiles().orEmpty().filter { it != apk }.forEach(File::deleteRecursively)
    }
}
