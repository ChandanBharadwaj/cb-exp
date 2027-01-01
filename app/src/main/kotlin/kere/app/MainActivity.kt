package kere.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {
    private val model: MoneyModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        setContent {
            val dark = isSystemInDarkTheme()
            // Home's colour reaches behind the clock, whichever theme the phone uses.
            val darkClock = when {
                model.sheet != null -> false
                model.tab == Tab.HOME -> model.month.standing != Standing.OVER
                else -> !dark
            }
            SideEffect { WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = darkClock }
            KereTheme(dark) { KereApp(model) }
        }
    }
}
