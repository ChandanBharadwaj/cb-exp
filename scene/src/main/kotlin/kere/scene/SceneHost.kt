package kere.scene

import android.content.Context
import android.view.Surface
import android.view.SurfaceView
import com.google.android.filament.Engine
import com.google.android.filament.Filament
import com.google.android.filament.Renderer
import com.google.android.filament.SwapChain
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.UiHelper
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Connects [KereScene] to an Android surface. Use it from the main thread only. */
class SceneHost private constructor(context: Context, meshes: SceneMeshes) {
    val view = SurfaceView(context)

    /** Called when the surface is ready or has changed size, because it then needs a new frame. */
    var onSurfaceChanged: () -> Unit = {}

    private val engine: Engine = Engine.create()
    private val renderer: Renderer = engine.createRenderer()
    private val scene = KereScene(engine, meshes) { name -> context.readAsset("materials/$name.filamat") }
    private val display = DisplayHelper(context)
    private val surface = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private var swapChain: SwapChain? = null
    private var sized = false

    init {
        surface.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                releaseSwapChain()
                swapChain = engine.createSwapChain(surface)
                display.attach(renderer, view.display)
                onSurfaceChanged()
            }

            override fun onDetachedFromSurface() {
                display.detach()
                releaseSwapChain()
            }

            override fun onResized(width: Int, height: Int) {
                if (width <= 0 || height <= 0) return
                scene.resize(width, height)
                sized = true
                onSurfaceChanged()
            }
        }
        surface.attachTo(view)
    }

    /** Returns false if nothing was drawn, either without a surface or to keep up with the screen. */
    fun render(frame: FrameState, frameTimeNanos: Long): Boolean {
        val target = swapChain ?: return false
        if (!sized) return false
        scene.apply(frame)
        if (!renderer.beginFrame(target, frameTimeNanos)) return false
        renderer.render(scene.view)
        renderer.endFrame()
        return true
    }

    fun destroy() {
        onSurfaceChanged = {}
        surface.detach()
        releaseSwapChain()
        scene.destroy()
        engine.destroyRenderer(renderer)
        engine.destroy()
    }

    private fun releaseSwapChain() {
        swapChain?.let {
            engine.destroySwapChain(it)
            engine.flushAndWait()
        }
        swapChain = null
    }

    companion object {
        /** Null when this phone cannot run the 3D scene. */
        fun create(context: Context, meshes: SceneMeshes): SceneHost? = try {
            Filament.init()
            SceneHost(context, meshes)
        } catch (_: IllegalStateException) {
            null
        } catch (_: LinkageError) {
            null
        }
    }
}

private fun Context.readAsset(path: String): ByteBuffer {
    val bytes = assets.open(path).use { it.readBytes() }
    return ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).apply { flip() }
}
