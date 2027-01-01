package kere.app

import android.content.Context
import androidx.core.content.edit
import java.time.LocalDate

/** What the owner saw last time, so the water can move from there. */
interface LastSeen {
    var level: Float?
    var openedOn: LocalDate?
}

class StoredLastSeen(context: Context) : LastSeen {
    private val store = context.getSharedPreferences("last_seen", Context.MODE_PRIVATE)

    override var level: Float?
        get() = if (store.contains("level")) store.getFloat("level", 0f) else null
        set(value) = store.edit { if (value == null) remove("level") else putFloat("level", value) }

    override var openedOn: LocalDate?
        get() = store.getString("day", null)?.let(LocalDate::parse)
        set(value) = store.edit { putString("day", value?.toString()) }
}
