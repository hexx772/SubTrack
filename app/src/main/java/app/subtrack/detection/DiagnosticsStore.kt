package app.subtrack.detection

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** One money-looking message of an allowed source that was not recorded. */
@Serializable
data class MissedMessage(val packageName: String, val time: Long, val reason: MissReason, val text: String)

@Serializable
data class Diagnostics(val enabled: Boolean = false, val entries: List<MissedMessage> = emptyList())

/**
 * Opt-in, on-device only. Lives in a file under `noBackupFilesDir`, so it never enters a backup; keeps the last
 * [MAX_ENTRIES] messages for [MAX_AGE_MS]. Turning it off deletes everything.
 */
class DiagnosticsStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(load())
    val state: StateFlow<Diagnostics> = _state

    @Synchronized
    fun setEnabled(enabled: Boolean) = save(Diagnostics(enabled))

    @Synchronized
    fun add(message: MissedMessage, now: Long = System.currentTimeMillis()) {
        val current = _state.value
        if (!current.enabled) return
        val text = message.text.take(MAX_TEXT)
        val others = current.entries.filterNot { it.packageName == message.packageName && it.text == text }
        save(Diagnostics(true, fresh(listOf(message.copy(text = text)) + others, now)))
    }

    /** Drops entries older than [MAX_AGE_MS]. */
    @Synchronized
    fun prune(now: Long = System.currentTimeMillis()) {
        val current = _state.value
        val kept = fresh(current.entries, now)
        if (kept.size != current.entries.size) save(current.copy(entries = kept))
    }

    private fun fresh(entries: List<MissedMessage>, now: Long) =
        entries.filter { now - it.time <= MAX_AGE_MS }.take(MAX_ENTRIES)

    private fun load(): Diagnostics = try {
        if (file.exists()) {
            json.decodeFromString(Diagnostics.serializer(), file.readText())
                .let { it.copy(entries = fresh(it.entries, System.currentTimeMillis())) }
        } else {
            Diagnostics()
        }
    } catch (e: Exception) {
        Diagnostics()
    }

    private fun save(value: Diagnostics) {
        try {
            if (value == Diagnostics()) file.delete() else file.writeText(json.encodeToString(Diagnostics.serializer(), value))
        } catch (e: Exception) {
            // Best effort: diagnostics must never break detection.
        }
        _state.value = value
    }

    companion object {
        const val MAX_ENTRIES = 20
        const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
        private const val MAX_TEXT = 500

        fun create(context: Context) = DiagnosticsStore(File(context.noBackupFilesDir, "diagnostics.json"))
    }
}
