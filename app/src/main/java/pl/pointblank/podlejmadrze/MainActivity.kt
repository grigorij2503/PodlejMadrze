package pl.pointblank.podlejmadrze

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import pl.pointblank.podlejmadrze.ui.PointBlankSplashScreen
import pl.pointblank.podlejmadrze.ui.SoilApp
import pl.pointblank.podlejmadrze.ui.SoilTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent {
            SoilTheme {
                var showStudioLogo by rememberSaveable { mutableStateOf(true) }
                SideEffect {
                    if (showStudioLogo) {
                        enableEdgeToEdge(
                            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                        )
                    } else {
                        enableEdgeToEdge()
                    }
                }
                if (showStudioLogo) PointBlankSplashScreen { showStudioLogo = false } else SoilApp()
            }
        }
    }
}
