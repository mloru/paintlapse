package it.mirkolorusso.paintlapse.update

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.ui.theme.PaintLapseTheme
import kotlinx.coroutines.launch

/**
 * Innesco provvisorio dell'aggiornamento, SOLO nel build type staging (la 05 lo sostituisce con
 * avvio dell'app + worker). Si apre con:
 * `adb shell am start -n it.mirkolorusso.paintlapse/.update.DebugUpdateActivity`
 */
class DebugUpdateActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = (application as PaintLapseApp).container.updateManager
        setContent {
            PaintLapseTheme {
                val state by manager.state.collectAsStateWithLifecycle()
                val scope = rememberCoroutineScope()
                var lanciata by rememberSaveable { mutableIntStateOf(0) }
                // Il sistema chiede conferma all'utente: l'attività è in primo piano, quindi può lanciarla.
                (state as? UpdateState.NeedsUserAction)?.let { s ->
                    // Una sola volta per richiesta: la rotazione ricrea l'attività ma non deve rilanciare la conferma.
                    LaunchedEffect(s) {
                        val key = System.identityHashCode(s.intent)
                        if (lanciata != key) {
                            lanciata = key
                            startActivity(s.intent)
                        }
                    }
                }
                Column(
                    Modifier.safeDrawingPadding().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("Aggiornamento (staging)", style = MaterialTheme.typography.titleLarge)
                    Text("Stato: ${describe(state)}")
                    Button(onClick = { scope.launch { manager.checkAndInstall() } }) { Text("Controlla") }
                    Button(onClick = {
                        startActivity(
                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$packageName".toUri()),
                        )
                    }) { Text("Apri impostazioni") }
                }
            }
        }
    }

    private fun describe(s: UpdateState): String = when (s) {
        is UpdateState.Failed -> "Failed(${s.error}, versione ${s.versionCode})"
        is UpdateState.NeedsUserAction -> "NeedsUserAction"
        else -> s.toString()
    }
}
