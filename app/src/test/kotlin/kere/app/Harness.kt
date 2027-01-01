package kere.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import kere.app.data.Repo
import kere.app.ui.KereApp
import kere.money.Store
import kere.money.toJson
import java.io.File
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit

/** Runs saves at once, on the calling thread, so a test never waits for the disk. */
private class Inline : AbstractExecutorService() {
    override fun execute(command: Runnable) = command.run()
    override fun shutdown() = Unit
    override fun shutdownNow(): MutableList<Runnable> = mutableListOf()
    override fun isShutdown() = false
    override fun isTerminated() = false
    override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
}

/** A model over a given record, with a stand-in phone. */
fun modelOf(store: Store, device: FakeDevice = FakeDevice()): KereModel {
    val file = File.createTempFile("kere", ".json").apply { writeText(store.toJson()); deleteOnExit() }
    val lock = File.createTempFile("kere", ".lock").apply { delete(); deleteOnExit() }
    // Few rounds, so a test does not spend its time hashing.
    return KereModel(Repo(file, Inline()), device, kere.app.data.Gate(lock, rounds = 1000, tick = { device.ticks }))
}

fun ComposeContentTestRule.show(model: KereModel) = setContent { KereApp(model) }

/** Saves a picture of the screen under app/build/shots, for a person to look at. */
fun ComposeContentTestRule.shot(name: String) {
    val dir = File("build/shots").apply { mkdirs() }
    onRoot().captureToImage() // The first picture after a change can be the frame before it.
    File(dir, "$name.png").outputStream().use { onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
}
