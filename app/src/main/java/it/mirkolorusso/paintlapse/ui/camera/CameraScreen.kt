package it.mirkolorusso.paintlapse.ui.camera

import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.provider.Settings
import android.view.OrientationEventListener
import androidx.camera.compose.CameraXViewfinder
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface as MaterialSurface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.photo.ShotError
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Per quanto la conferma «Foto salvata» resta sull'anteprima prima di tornare alla lista. */
private const val CONFIRMATION_MILLIS = 1_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    paintingId: Long,
    onShotSaved: () -> Unit,
    onEditCanvas: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CameraViewModel = rememberCameraViewModel(paintingId),
) {
    val context = LocalContext.current
    val permission = rememberCameraPermission()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }

    LockPortrait()
    WatchDeviceTurn(viewModel::onDeviceTurned)

    // Messaggio dell'errore: il testo si risolve qui (serve il Context), poi l'errore si consuma nel ViewModel.
    val error = uiState.error
    val errorText = error?.let { stringResource(it.messageRes()) }
    LaunchedEffect(error) {
        if (errorText != null) {
            snackbarHost.showSnackbar(errorText)
            viewModel.onErrorShown()
        }
    }

    // Conferma breve, poi la lista (che mostra «N sessioni»). Se la schermata esce prima, l'effetto si annulla.
    LaunchedEffect(uiState.check) {
        if (uiState.check == ShotCheck.DONE) {
            delay(CONFIRMATION_MILLIS)
            onShotSaved()
        }
    }

    when (uiState.check) {
        ShotCheck.RETAKE -> CheckDialog(
            R.string.camera_rifai_titolo, R.string.camera_rifai_testo,
            R.string.camera_rifai to viewModel::retake, R.string.camera_va_bene to viewModel::acceptShot,
        )
        ShotCheck.CUT -> CheckDialog(
            R.string.camera_tagliata_titolo, R.string.camera_tagliata_testo,
            R.string.camera_rifai to viewModel::retake, R.string.camera_tagliata_tieni to viewModel::keepCut,
        )
        ShotCheck.BLURRED -> CheckDialog(
            R.string.camera_mossa_titolo, R.string.camera_mossa_testo,
            R.string.camera_rifai to viewModel::retakeReplacing, R.string.camera_tagliata_tieni to viewModel::acceptShot,
        )
        ShotCheck.UNEVEN -> CheckDialog(
            R.string.camera_luce_titolo, R.string.camera_luce_testo,
            R.string.camera_rifai to viewModel::retakeReplacing, R.string.camera_tagliata_tieni to viewModel::acceptShot,
        )
        ShotCheck.CANVAS_NOT_FOUND -> CheckDialog(
            R.string.camera_tela_titolo, R.string.camera_tela_testo,
            R.string.camera_tela_indica to onEditCanvas, R.string.camera_rifai to viewModel::retake,
        )
        else -> Unit
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(uiState.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                // Qui e non accanto a «Contorno»: in basso non c'è più spazio, e al primo scatto quella riga non c'è.
                actions = {
                    if (permission.state == CameraPermissionState.GRANTED) {
                        ToggleChip(R.string.camera_consigli, uiState.tips, viewModel::onTipsChange, Modifier.padding(end = 12.dp))
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
            if (permission.state == CameraPermissionState.GRANTED) {
                CameraPreview(viewModel, uiState)
            }
            // In alto e non in basso (posto di Scaffold): non deve coprire il pulsante, serve per riprovare subito.
            SnackbarHost(snackbarHost, Modifier.align(Alignment.TopCenter))
            CameraPermissionMessage(
                state = permission.state,
                onRetry = permission.request,
                onOpenSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()),
                    )
                },
            )
        }
    }
}

/** Domanda dopo uno scatto. Non si chiude toccando fuori: la foto è già salvata, ma lei deve sapere com'è andata. */
@Composable
private fun CheckDialog(title: Int, text: Int, confirm: Pair<Int, () -> Unit>, dismiss: Pair<Int, () -> Unit>) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(text)) },
        confirmButton = { TextButton(onClick = confirm.second) { Text(stringResource(confirm.first)) } },
        dismissButton = { TextButton(onClick = dismiss.second) { Text(stringResource(dismiss.first)) } },
    )
}

/** Lo schermo resta in verticale, ma si segue come è tenuto il telefono: serve a girare la prima foto dalla parte giusta. */
@Composable
private fun WatchDeviceTurn(onTurned: (Int) -> Unit) {
    val context = LocalContext.current
    DisposableEffect(context, onTurned) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) = onTurned(orientation)
        }
        listener.enable()
        onDispose { listener.disable() }
    }
}

/**
 * Blocca in verticale l'Activity finché questa schermata è in composizione, poi ripristina il valore di prima
 * (la lista resta libera di ruotare). Paragone PHP: un `try/finally` che imposta e rimette un'impostazione globale.
 * Così tutte le foto di un quadro hanno lo stesso orientamento rispetto al telefono e non si ruota durante lo scatto.
 */
@Composable
private fun LockPortrait() {
    val context = LocalContext.current
    DisposableEffect(context) {
        val activity = context.findActivity() ?: return@DisposableEffect onDispose { }
        // Il valore da ripristinare viene dal manifest, non da `activity.requestedOrientation`: dopo la morte del processo
        // il sistema conserva l'ultimo valore richiesto e il nuovo processo leggerebbe «verticale» (e lo ripristinerebbe).
        val previous = activity.packageManager.getActivityInfo(activity.componentName, 0).screenOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose { activity.requestedOrientation = previous }
    }
}

/** Il `Context` di Compose può essere un wrapper (tema, ecc.): si risale fino all'Activity. */
private tailrec fun android.content.Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Anteprima 4:3 intera (bande nere ai lati se serve): mostra esattamente ciò che verrà scattato. Allineata in alto:
 * lo spazio nero che avanza sta sotto, dove vanno il pannello e lo scatto, senza coprire il bordo inferiore della tela.
 */
@Composable
private fun CameraPreview(viewModel: CameraViewModel, uiState: CameraUiState) {
    val context = LocalContext.current
    // Il LifecycleOwner della voce di navigazione: uscendo la coroutine viene cancellata e la camera si libera.
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(lifecycleOwner) {
        viewModel.bindToCamera(context.applicationContext, lifecycleOwner)
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        val request = uiState.surfaceRequest
        if (request != null) {
            CameraXViewfinder(
                surfaceRequest = request,
                contentScale = ContentScale.Fit,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize().testTag("anteprima"),
            )
        }
        // Stesso Box, stessa Fit/TopCenter dell'anteprima: foto e anteprima sono entrambe 3:4 e occupano lo stesso rettangolo.
        // Solo con la camera in funzione (non sul nero), e senza intercettare i tocchi (Image non è cliccabile).
        val overlay = uiState.overlay
        if (request != null && overlay != null && uiState.overlayVisible) {
            Image(
                bitmap = overlay,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                alignment = Alignment.TopCenter,
                alpha = uiState.opacity,
                modifier = Modifier.fillMaxSize().testTag("overlay"),
            )
        }
        if (request != null) SnapOutline(viewModel.snap)
        if (request != null && uiState.tips) {
            uiState.hasPreviousShot?.let { Tips(firstShot = !it, Modifier.align(Alignment.TopCenter)) }
        }
        if (uiState.unavailable) {
            Text(stringResource(R.string.camera_non_disponibile), color = Color.White)
        } else {
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    uiState.hasPreviousShot == false -> FirstShotHint()
                    uiState.overlay != null -> OverlayControls(
                        opacity = uiState.opacity,
                        visible = uiState.overlayVisible,
                        onOpacityChange = viewModel::onOpacityChange,
                        onOpacityChangeFinished = viewModel::onOpacityChangeFinished,
                        onToggle = viewModel::toggleOverlay,
                        snap = uiState.snapEnabled,
                        onSnapChange = viewModel::onSnapChange,
                    )
                }
                ShutterButton(
                    saving = uiState.saving,
                    enabled = uiState.cameraReady && !uiState.saving && uiState.check == null,
                    onClick = viewModel::capture,
                    // Poco margine: su schermi corti il pannello non deve salire sopra la tela inquadrata.
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                )
            }
        }
        if (uiState.check == ShotCheck.CHECKING || uiState.check == ShotCheck.DONE) {
            MaterialSurface(
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.align(Alignment.Center),
            ) {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val checking = uiState.check == ShotCheck.CHECKING
                    Text(
                        stringResource(if (checking) R.string.camera_controllo else R.string.camera_foto_salvata),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (checking && uiState.canSkipCheck) {
                        TextButton(onClick = viewModel::skipCheck) {
                            Text(stringResource(R.string.camera_non_aspettare), color = MaterialTheme.colorScheme.inversePrimary)
                        }
                    }
                }
            }
        }
    }
}

private val PanelColor = Color.Black.copy(alpha = 0.6f)

/** Cosa controllare prima di scattare. Poche righe: coprono il bordo alto dell'anteprima, e chi le conosce le spegne. */
@Composable
private fun Tips(firstShot: Boolean, modifier: Modifier = Modifier) {
    Text(
        stringResource(if (firstShot) R.string.camera_consigli_prima else R.string.camera_consigli_altre),
        modifier.fillMaxWidth().background(PanelColor).padding(horizontal = 16.dp, vertical = 6.dp),
        color = Color.White,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
    )
}

/** Un interruttore piccolo, con la spunta quando è acceso. */
@Composable
private fun ToggleChip(label: Int, selected: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, labelColor: Color = Color.Unspecified) {
    FilterChip(
        selected = selected,
        onClick = { onChange(!selected) },
        label = { Text(stringResource(label)) },
        modifier = modifier,
        leadingIcon = if (selected) ({ Text("✓", Modifier.clearAndSetSemantics {}) }) else null,
        colors = FilterChipDefaults.filterChipColors(labelColor = labelColor),
    )
}

/** Primo scatto: la tela è ancora vuota, non c'è nulla da sovrapporre. */
@Composable
private fun FirstShotHint() {
    Column(
        Modifier.fillMaxWidth().background(PanelColor).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.camera_primo_scatto), color = Color.White, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(stringResource(R.string.camera_primo_scatto_perche), color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

/** Etichetta, valore, «Contorno» acceso o spento, «Nascondi foto»/«Mostra foto» e slider 0–100% a passi di 5 (steps = 19 → 20 intervalli). */
@Composable
private fun OverlayControls(
    opacity: Float,
    visible: Boolean,
    onOpacityChange: (Float) -> Unit,
    onOpacityChangeFinished: () -> Unit,
    onToggle: () -> Unit,
    snap: Boolean,
    onSnapChange: (Boolean) -> Unit,
) {
    val percent = "${(opacity * 100).roundToInt()}%"
    val sliderDescription = stringResource(R.string.camera_overlay_opacita)
    // SliderState tiene il valore dentro lo slider; qui lo si riallinea a ogni ricomposizione: la fonte di verità resta il ViewModel.
    val sliderState = remember { SliderState(value = opacity, steps = 19) }
    sliderState.value = opacity
    Column(Modifier.fillMaxWidth().background(PanelColor).padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Due righe accanto al pulsante (alto già 48 dp): una riga in più sopra coprirebbe il bordo basso della tela.
            Column(Modifier.weight(1f)) {
                if (visible) {
                    Text(
                        stringResource(R.string.camera_overlay_guida),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(
                    stringResource(R.string.camera_overlay_etichetta, percent),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    // Lo slider porta già nome e valore: TalkBack non deve leggere la percentuale due volte.
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            ToggleChip(R.string.camera_contorno, snap, onSnapChange, labelColor = Color.White)
            TextButton(onClick = onToggle) {
                Text(stringResource(if (visible) R.string.camera_overlay_nascondi else R.string.camera_overlay_mostra), color = Color.White)
            }
        }
        Slider(
            state = sliderState,
            onValueChange = onOpacityChange,
            onValueChangeFinished = onOpacityChangeFinished,
            enabled = visible,
            modifier = Modifier.semantics {
                contentDescription = sliderDescription
                stateDescription = percent
            },
        )
    }
}

/** Pulsante dello scatto: cerchio bianco da 80 dp con anello; durante il salvataggio mostra l'avanzamento. */
@Composable
private fun ShutterButton(saving: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.camera_scatta)
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.White,
            contentColor = Color.Black,
            disabledContainerColor = Color.White.copy(alpha = 0.5f),
            disabledContentColor = Color.Black,
        ),
        modifier = modifier.size(80.dp).semantics { contentDescription = description },
    ) {
        if (saving) {
            CircularProgressIndicator(modifier = Modifier.size(36.dp), color = Color.Black)
        } else {
            Box(Modifier.size(60.dp).border(3.dp, Color.Black, CircleShape))
        }
    }
}

private fun ShotError.messageRes(): Int = when (this) {
    ShotError.CameraClosed -> R.string.camera_errore_chiusa
    ShotError.CaptureFailed -> R.string.camera_errore_scatto
    ShotError.LowStorage -> R.string.camera_errore_spazio
    ShotError.PaintingMissing -> R.string.camera_errore_quadro
    ShotError.SaveFailed -> R.string.camera_errore_salvataggio
}
