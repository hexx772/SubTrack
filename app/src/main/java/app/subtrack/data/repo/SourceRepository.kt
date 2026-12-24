package app.subtrack.data.repo

import app.subtrack.detection.SourceChoice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Which apps the user (or a strong first match) switched on or off. Kept with the settings, so updates keep it. */
class SourceRepository(private val settings: SettingsRepository) {
    private val serializer = MapSerializer(String.serializer(), SourceChoice.serializer())

    fun observe(): Flow<Map<String, SourceChoice>> = settings.sourcesJson.map(::decode)

    private suspend fun all(): Map<String, SourceChoice> = observe().first()

    suspend fun choice(packageName: String): SourceChoice? = all()[packageName]

    suspend fun blocked(): Set<String> = all().filterValues { !it.on }.keys

    /** A switch or "Add app": the user's word, which nothing automatic overrides. */
    suspend fun set(packageName: String, on: Boolean) = edit { it[packageName] = SourceChoice(on) }

    /** Adds an app that was never chosen. False when there already is a choice, which stays as it is. */
    suspend fun autoAdd(packageName: String, at: Long): Boolean {
        var added = false
        edit {
            added = packageName !in it
            if (added) it[packageName] = SourceChoice(on = true, auto = true, addedAt = at)
        }
        return added
    }

    /** Switches [packageName] off and returns what it was, so its automatic records can be undone. */
    suspend fun reject(packageName: String): SourceChoice? {
        var before: SourceChoice? = null
        edit {
            before = it[packageName]
            it[packageName] = SourceChoice(on = false)
        }
        return before
    }

    private suspend fun edit(change: (MutableMap<String, SourceChoice>) -> Unit) =
        settings.editSourcesJson { raw ->
            Json.encodeToString(serializer, decode(raw).toMutableMap().also(change))
        }

    private fun decode(raw: String): Map<String, SourceChoice> = try {
        if (raw.isEmpty()) emptyMap() else Json.decodeFromString(serializer, raw)
    } catch (e: Exception) {
        emptyMap()
    }
}
