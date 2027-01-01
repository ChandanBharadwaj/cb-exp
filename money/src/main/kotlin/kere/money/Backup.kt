package kere.money

import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
private val pretty = Json { prettyPrint = true; encodeDefaults = false }

/** The newest format this version of the app can read. */
const val FORMAT_VERSION = 1

fun Store.toJson(): String = json.encodeToString(Store.serializer(), this)

fun storeFromJson(text: String): Store = json.decodeFromString(Store.serializer(), text)

/** The backup file: everything except positions, because the file is not locked. Places keep their names only. */
fun Store.toBackup(): String = pretty.encodeToString(
    Store.serializer(),
    // The map address is left out too: an owner's own address can hold the key of a map service.
    copy(payments = payments.map { it.copy(spot = null) }, places = places.map { it.copy(lat = null, lon = null) }, settings = settings.copy(tileUrl = Settings.DEFAULT_TILES)),
)

/** A map address is used only over an encrypted connection, and must say where the three numbers of a map picture go. */
fun tileAddressOk(url: String): Boolean = url.startsWith("https://") && listOf("{z}", "{x}", "{y}").all { it in url } && url.none { it.isWhitespace() }

sealed interface Restored {
    data class Ok(val store: Store) : Restored
    data class Refused(val reason: String) : Restored
}

/** Checks a whole backup file before anything is replaced. */
fun readBackup(text: String): Restored {
    val store = try {
        storeFromJson(text)
    } catch (e: Exception) {
        return Restored.Refused("That file is not a Kere backup. Your data has not changed.")
    }
    if (store.formatVersion > FORMAT_VERSION) return Restored.Refused("That backup is from a newer version of Kere. Update the app first. Your data has not changed.")
    val ids = store.payments.map { it.id }
    val broken = ids.size != ids.toSet().size || store.payments.any { it.paise <= 0 } || (ids.maxOrNull() ?: 0) >= store.nextId ||
        store.payments.any { p -> p.accountId != null && store.account(p.accountId) == null }
    if (broken) return Restored.Refused("That backup is damaged. Your data has not changed.")
    // A backup never decides where this phone fetches its map from.
    return Restored.Ok(store.copy(settings = store.settings.copy(tileUrl = Settings.DEFAULT_TILES)))
}
