package app.plainwright.scan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import app.plainwright.common.about.AboutPlainwrightScreen
import app.plainwright.common.theme.PlainwrightColors
import app.plainwright.common.theme.PlainwrightTheme

/** ScanWright's colour: teal, with ink text on top of it. */
val ScanTeal = Color(0xFF0D9488)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PlainwrightTheme(accent = ScanTeal, onAccent = PlainwrightColors.Ink) {
                var showAbout by rememberSaveable { mutableStateOf(false) }
                if (showAbout) {
                    BackHandler { showAbout = false }
                    AboutPlainwrightScreen(
                        appName = getString(R.string.app_name),
                        versionName = BuildConfig.VERSION_NAME,
                        repo = "scanwright",
                        onBack = { showAbout = false },
                    )
                } else {
                    ScansHomeScreen(onAbout = { showAbout = true })
                }
            }
        }
    }
}
