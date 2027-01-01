package kere.app

import android.app.Application
import kere.app.data.Repo
import kere.app.data.Reminders
import java.io.File

class KereApplication : Application() {
    val repo: Repo by lazy { Repo(File(filesDir, "kere.json"), seal = kere.app.data.KeystoreSeal()) }

    override fun onCreate() {
        super.onCreate()
        Reminders.schedule(this)
    }
}
