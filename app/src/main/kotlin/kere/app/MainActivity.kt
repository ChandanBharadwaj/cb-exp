package kere.app

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.core.view.WindowCompat
import kere.scene.SceneHost
import kere.scene.SceneMeshes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private lateinit var lake: LakeController
    private lateinit var tilt: TiltSensor
    private var scene: SceneStatus by mutableStateOf(SceneStatus.Loading)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        lake = LakeController(
            lastSeen = StoredLastSeen(this),
            haptic = { window.decorView.performHapticFeedback(hapticConstant(it)) },
        )
        tilt = TiltSensor(this, lake::tilt)
        setContent {
            LakeScreen(lake, scene)
            SystemBarIcons(lake, scene)
            LaunchedEffect(Unit) {
                // Let the exact number reach the screen before any 3D work starts.
                withFrameNanos { }
                withFrameNanos { }
                val meshes = withContext(Dispatchers.Default) { SceneMeshes() }
                val host = SceneHost.create(this@MainActivity, meshes)
                scene = if (host != null) SceneStatus.Ready(host) else SceneStatus.Unavailable
                if (host == null) lake.openWithoutScene()
            }
        }
    }

    /** Keeps the clock and system buttons readable on whatever ground is behind them. */
    @Composable
    private fun SystemBarIcons(lake: LakeController, scene: SceneStatus) {
        val paleTop by remember(scene) {
            derivedStateOf { scene == SceneStatus.Unavailable || lake.sheet == null && lake.dive < 0.5f }
        }
        val paleBottom = lake.sheet != null
        LaunchedEffect(paleTop, paleBottom) {
            WindowCompat.getInsetsController(window, window.decorView).run {
                isAppearanceLightStatusBars = paleTop
                isAppearanceLightNavigationBars = paleBottom
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val animationScale = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        if (animationScale == 0f) lake.useReducedMotion(true)
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        lake.useBatterySaver(power.isPowerSaveMode)
        if (!power.isPowerSaveMode) tilt.start()
    }

    override fun onPause() {
        tilt.stop()
        super.onPause()
    }

    override fun onDestroy() {
        (scene as? SceneStatus.Ready)?.host?.destroy()
        scene = SceneStatus.Loading
        super.onDestroy()
    }
}
