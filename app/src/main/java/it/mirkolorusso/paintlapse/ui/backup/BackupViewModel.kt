package it.mirkolorusso.paintlapse.ui.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.backup.BackupIndex
import it.mirkolorusso.paintlapse.backup.BackupManager
import it.mirkolorusso.paintlapse.backup.BackupSettings
import it.mirkolorusso.paintlapse.backup.BackupStore
import it.mirkolorusso.paintlapse.backup.DocumentFolder
import it.mirkolorusso.paintlapse.backup.FolderContent
import it.mirkolorusso.paintlapse.backup.RestoreResult
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Copia trovata nella cartella scelta: si chiede se ripristinarla. */
data class FoundBackup(val folder: Uri, val index: BackupIndex)

enum class BackupProblem { UNREADABLE, FOLDER_ERROR, RESTORE_FAILED }

data class BackupUiState(
    val settings: BackupSettings = BackupSettings(),
    val busy: Boolean = false,
    val found: FoundBackup? = null,
    val restored: RestoreResult? = null,
    val problem: BackupProblem? = null,
)

class BackupViewModel(
    private val context: Context,
    private val manager: BackupManager,
    private val store: BackupStore,
    /** Il ripristino deve finire anche se lei esce dalla schermata. */
    private val appScope: CoroutineScope,
    private val requestBackup: () -> Unit,
    private val requestAlignment: () -> Unit,
) : ViewModel() {
    private val local = MutableStateFlow(BackupUiState())

    val uiState: StateFlow<BackupUiState> = combine(local, store.settings) { state, settings -> state.copy(settings = settings) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BackupUiState(store.settings.value))

    /** Una sola strada per «scegli la cartella» e «ripristina»: decide ciò che c'è dentro. */
    fun onFolderPicked(folder: Uri) = work(BackupProblem.FOLDER_ERROR) {
        // Senza questo il permesso finirebbe con il processo.
        context.contentResolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        when (val content = manager.inspect(DocumentFolder(context, folder), store.ownId)) {
            FolderContent.Empty, FolderContent.Ours -> {
                store.adopt(folder.toString())
                requestBackup()
            }
            is FolderContent.Other -> local.update { it.copy(found = FoundBackup(folder, content.index)) }
            FolderContent.Unreadable -> local.update { it.copy(problem = BackupProblem.UNREADABLE) }
        }
    }

    fun dismissFound() = local.update { it.copy(found = null) }

    fun restore() {
        val found = local.value.found ?: return
        local.update { it.copy(found = null) }
        work(BackupProblem.RESTORE_FAILED) {
            val result = manager.restore(DocumentFolder(context, found.folder), found.index)
            // Se manca qualcosa la copia vecchia resta com'è: proseguirla cancellerebbe ciò che non si è riusciti a leggere.
            if (result.missing == 0) {
                store.adopt(found.folder.toString(), found.index.backupId)
                requestBackup()
            }
            requestAlignment()
            local.update { it.copy(restored = result) }
        }
    }

    fun backUpNow() = requestBackup()

    private fun work(onError: BackupProblem, block: suspend () -> Unit) {
        if (local.value.busy) return
        local.update { it.copy(busy = true, problem = null, restored = null) }
        appScope.launch {
            try {
                block()
            } catch (e: IOException) {
                Log.w("Copia", "operazione non riuscita", e)
                local.update { it.copy(problem = onError) }
            } catch (e: SecurityException) {
                Log.w("Copia", "permesso negato", e)
                local.update { it.copy(problem = onError) }
            } finally {
                local.update { it.copy(busy = false) }
            }
        }
    }
}

/** Es. «Documents/Quadri», per farle riconoscere la cartella. */
fun folderLabel(folder: String): String =
    runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(folder)).substringAfter(':') }.getOrDefault("").ifEmpty { "…" }

@Composable
fun rememberBackupViewModel(): BackupViewModel {
    val app = LocalContext.current.applicationContext as PaintLapseApp
    return viewModel(factory = viewModelFactory { initializer { app.container.backupViewModel() } })
}
