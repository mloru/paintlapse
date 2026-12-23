package it.mirkolorusso.paintlapse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import it.mirkolorusso.paintlapse.navigation.AppNavigation
import it.mirkolorusso.paintlapse.ui.theme.PaintLapseTheme

class MainActivity : ComponentActivity() {
    private val coordinator get() = (application as PaintLapseApp).container.updateCoordinator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // La rotazione ricrea l'attività (savedInstanceState != null) ma non deve ricontrollare: lo decide il coordinatore.
        coordinator.checkOnStart(isRecreation = savedInstanceState != null)
        setContent {
            PaintLapseTheme { AppNavigation() }
        }
    }

    override fun onResume() {
        super.onResume()
        coordinator.onResume()
    }
}
