package app.slothie.focus

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context

/** The most recently resumed app, folded from a stream of usage events. */
class ForegroundTracker {
    var current: String? = null
        private set

    fun onEvent(type: Int, pkg: String) {
        if (type == RESUMED) current = pkg
    }

    companion object {
        /** UsageEvents.Event.ACTIVITY_RESUMED (named MOVE_TO_FOREGROUND before API 29; same value). */
        const val RESUMED = 1
    }
}

/** Which app is in front, read from usage events. Needs usage access, not accessibility. */
class UsageForeground(context: Context) {
    private val usage = context.getSystemService(UsageStatsManager::class.java)
    private val tracker = ForegroundTracker()
    private var queriedUntil = 0L

    fun current(nowMs: Long): String? {
        // The first look goes back far enough to find the app already open; after that each
        // query overlaps the last slightly so an event landing on the boundary isn't missed.
        val from = if (queriedUntil == 0L) nowMs - LOOKBACK_MS else queriedUntil - OVERLAP_MS
        val events = usage?.queryEvents(from, nowMs) ?: return tracker.current
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            event.packageName?.let { tracker.onEvent(event.eventType, it) }
        }
        queriedUntil = nowMs
        return tracker.current
    }

    private companion object {
        const val LOOKBACK_MS = 60 * 60_000L
        const val OVERLAP_MS = 2_000L
    }
}
