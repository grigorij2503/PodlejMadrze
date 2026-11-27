package pl.podlejmadrze.soilsense

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import pl.podlejmadrze.soilsense.ui.SoilApp
import pl.podlejmadrze.soilsense.ui.SoilTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SoilTheme { SoilApp() } }
    }
}
