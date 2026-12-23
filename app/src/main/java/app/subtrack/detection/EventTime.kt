package app.subtrack.detection

/** Event time of a notification and the "re-post of an old message" guard (pure, unit tested). */
object EventTime {
    const val STALE_MS = 15L * 60 * 1000

    /** The notification's own time: latest message time, else `when`; 0 when neither is set. */
    fun explicit(whenMs: Long, lastMessageTime: Long?): Long =
        lastMessageTime?.takeIf { it > 0 } ?: whenMs.takeIf { it > 0 } ?: 0L

    /** Transaction timestamp: the explicit event time, else the post time, else [now]. */
    fun resolve(explicit: Long, postTime: Long, now: Long): Long =
        explicit.takeIf { it > 0 } ?: postTime.takeIf { it > 0 } ?: now

    /** True for a notification whose own time is much older than its arrival (a re-post after update / reconnect). */
    fun isStale(explicit: Long, now: Long): Boolean = explicit > 0 && now - explicit > STALE_MS
}
