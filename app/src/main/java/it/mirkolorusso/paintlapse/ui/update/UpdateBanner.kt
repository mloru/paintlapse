package it.mirkolorusso.paintlapse.ui.update

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.mirkolorusso.paintlapse.BuildConfig
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.ui.news.NewsDialog

/** ViewModel dell'aggiornamento, legato alla voce di navigazione corrente. */
@Composable
fun rememberUpdateViewModel(): UpdateViewModel {
    val app = LocalContext.current.applicationContext as PaintLapseApp
    return viewModel(
        factory = viewModelFactory {
            initializer {
                UpdateViewModel(
                    app.container.updateCoordinator,
                    enabled = BuildConfig.UPDATE_MANIFEST_URL.isNotBlank(),
                    cameraDiagnostics = app.container.cameraDiagnosticsStore.record,
                    news = app.container.news,
                )
            }
        },
    )
}

/** Testo di un [UpdateMessage] con i suoi argomenti (anche quelli che sono risorse). */
@Composable
fun UpdateMessage.resolve(): String {
    val resolved = args.map { if (it is ResArg) stringResource(it.id, *it.args.toTypedArray()) else it }
    return stringResource(text, *resolved.toTypedArray())
}

/** Esegue l'azione scelta: impostazioni di sistema oppure installazione immediata (poi lancia la conferma, se arriva). */
@Composable
fun UpdateActionHandler(vm: UpdateViewModel, ui: UpdateUiState): (UpdateAction) -> Unit {
    val context = LocalContext.current
    // Il sistema chiede conferma: si lancia una volta sola per richiesta, anche se la UI si ricompone o ruota.
    LaunchedEffect(ui.confirmIntent) {
        ui.confirmIntent?.let {
            context.startActivity(it)
            vm.onConfirmLaunched()
        }
    }
    return { action ->
        when (action) {
            UpdateAction.OPEN_SETTINGS -> context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()),
            )
            UpdateAction.INSTALL_NOW, UpdateAction.RETRY -> vm.installNow()
        }
    }
}

/**
 * Banner in fondo alla lista dei quadri: nessuna notifica; si chiude con «Ho capito». «Novità» dice che cosa cambierà o, dopo un aggiornamento,
 * che cosa è cambiato: in questo caso, lette quelle, si chiude da solo.
 */
@Composable
fun UpdateBanner(modifier: Modifier = Modifier, vm: UpdateViewModel = rememberUpdateViewModel()) {
    val ui by vm.uiState.collectAsStateWithLifecycle()
    val onAction = UpdateActionHandler(vm, ui)
    val banner = ui.banner ?: return
    var showNews by rememberSaveable { mutableStateOf(false) }
    val news = if (ui.bannerIsUpdatedNotice) ui.news else ui.upcoming
    if (showNews && news.isNotEmpty()) {
        NewsDialog(news, onClose = {
            showNews = false
            if (ui.bannerIsUpdatedNotice) vm.dismissBanner()
        })
    }
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer, tonalElevation = 3.dp) {
        // Lo sfondo arriva fino al bordo, il contenuto no: con i tre tasti la barra di navigazione coprirebbe i pulsanti
        // (Scaffold non applica gli inset a una bottomBar scritta a mano).
        Column(
            Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(banner.resolve(), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (news.isNotEmpty()) TextButton(onClick = { showNews = true }) { Text(stringResource(R.string.novita_titolo)) }
                TextButton(onClick = vm::dismissBanner) {
                    Text(stringResource(if (banner.action == null) R.string.update_ho_capito else R.string.update_piu_tardi))
                }
                banner.action?.let { action ->
                    TextButton(onClick = { onAction(action) }) { Text(stringResource(action.label)) }
                }
            }
        }
    }
}
