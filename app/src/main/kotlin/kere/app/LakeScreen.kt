package kere.app

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kere.scene.SceneHost
import kotlinx.coroutines.channels.Channel

/** Above this text size, object labels move into a list below the scene. */
private const val LIST_TEXT_SCALE = 1.3f

/** Whether the 3D scene is still loading, running, or not possible on this phone. */
sealed interface SceneStatus {
    data object Loading : SceneStatus
    data class Ready(val host: SceneHost) : SceneStatus
    data object Unavailable : SceneStatus
}

@Composable
fun LakeScreen(
    lake: LakeController,
    scene: SceneStatus,
    picture: @Composable (Modifier) -> Unit = { SceneView(lake, scene, it) },
) {
    FrameLoop(lake, (scene as? SceneStatus.Ready)?.host)
    BackHandler(enabled = lake.sheet != null || lake.layer != Layer.SURFACE) {
        if (lake.sheet != null) lake.sheet = null else lake.rise()
    }
    Box(Modifier.fillMaxSize().background(Ground.sand)) {
        // A screen reader must not reach behind an open sheet.
        val behindSheet = if (lake.sheet != null) Modifier.clearAndSetSemantics { } else Modifier
        Column(Modifier.fillMaxSize().then(behindSheet)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    scene == SceneStatus.Unavailable -> FlatNumbers(lake)
                    LocalDensity.current.fontScale > LIST_TEXT_SCALE -> LargeTextLake(lake, picture)
                    else -> FullLake(lake, picture)
                }
            }
            LayerRow(lake, Modifier.fillMaxWidth().background(Ground.deep).navigationBarsPadding())
        }
        SheetLayer(lake)
    }
}

/**
 * Drives every movement from one clock. It draws at full speed while something moves, at half
 * speed for idle water, and stops after 10 quiet seconds until [LakeController] is woken.
 */
@Composable
private fun FrameLoop(lake: LakeController, host: SceneHost?) {
    LaunchedEffect(lake, host) {
        val wakes = Channel<Unit>(Channel.CONFLATED)
        lake.onWake { wakes.trySend(Unit) }
        host?.onSurfaceChanged = { lake.surfaceChanged() }
        var last = withFrameNanos { it }
        var framesDrawn = 0
        while (true) {
            if (lake.canRest && framesDrawn > 2) {
                wakes.receive()
                last = withFrameNanos { it }
            }
            val now = withFrameNanos { it }
            val seconds = (now - last) / 1e9f
            if (!lake.isBusy && seconds < IDLE_FRAME_SECONDS) continue
            last = now
            lake.tick(seconds)
            if (host != null && host.render(lake.frame, now)) {
                if (++framesDrawn == 2) lake.open()
            }
            if (host == null) framesDrawn++
        }
    }
}

private const val IDLE_FRAME_SECONDS = 0.030f

@Composable
private fun FullLake(lake: LakeController, picture: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = maxHeight
        lake.sceneShape(maxWidth / maxHeight)
        val hits = remember { HitMap() }
        picture(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().lakeGestures(lake, hits))
        ObjectLabels(lake, hits, Modifier.fillMaxSize())
        SlipLabel(lake, Modifier.fillMaxSize())
        MovingHeader(lake, height, Modifier.fillMaxSize())
        FadeCover(lake)
    }
}

/** At large text sizes the words get their own ground, and the scene keeps a fixed share. */
@Composable
private fun LargeTextLake(lake: LakeController, picture: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(if (lake.layer == Layer.SURFACE) Ground.teal else Ground.shallow)) {
        val sceneHeight = maxHeight * 0.42f
        lake.sceneShape(maxWidth / sceneHeight)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            StaticHeader(lake)
            Box(Modifier.fillMaxWidth().height(sceneHeight)) {
                val hits = remember { HitMap() }
                picture(Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().lakeGestures(lake, hits))
                FadeCover(lake)
            }
            ObjectList(lake)
        }
    }
}

@Composable
private fun SceneView(lake: LakeController, scene: SceneStatus, modifier: Modifier) {
    var covered by remember { mutableStateOf(true) }
    Box(modifier) {
        if (scene is SceneStatus.Ready) {
            // Without the clip, SurfaceView clears everything already drawn on the screen.
            AndroidView(factory = { scene.host.view }, modifier = Modifier.fillMaxSize().clipToBounds())
            LaunchedEffect(scene) {
                // Keep plain sky over the surface until it has a picture of its own.
                while (!lake.hasOpened) withFrameNanos { }
                covered = false
            }
        }
        if (covered) Box(Modifier.fillMaxSize().background(Ground.sand))
    }
}

@Composable
private fun FadeCover(lake: LakeController) {
    Box(
        Modifier.fillMaxSize().drawBehind {
            if (lake.fade > 0f) drawRect(lerp(Ground.sand, Ground.shallow, lake.dive), alpha = lake.fade)
        },
    )
}

/** Shown when 3D cannot start. The full numbers view arrives in build step 3. */
@Composable
private fun FlatNumbers(lake: LakeController) {
    Column(
        Modifier.fillMaxSize().background(Ground.plaster).verticalScroll(rememberScrollState())
            .statusBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        PlainText("3D is not available on this phone.", Type.strongBody, Ground.laterite)
        CalculationLines(lake)
        CategoryLines(lake)
    }
}

fun hapticConstant(haptic: Haptic) = when (haptic) {
    Haptic.LIGHT -> HapticFeedbackConstants.KEYBOARD_TAP
    Haptic.TICK -> HapticFeedbackConstants.CLOCK_TICK
    Haptic.CLICK -> HapticFeedbackConstants.LONG_PRESS
}
