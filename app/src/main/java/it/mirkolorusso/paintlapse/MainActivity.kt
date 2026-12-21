package it.mirkolorusso.paintlapse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import it.mirkolorusso.paintlapse.navigation.AppNavigation
import it.mirkolorusso.paintlapse.ui.theme.PaintLapseTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PaintLapseTheme { AppNavigation() }
        }
    }
}
