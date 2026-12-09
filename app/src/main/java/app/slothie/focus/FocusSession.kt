package app.slothie.focus

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.core.content.edit

/** Work for [workMinutes], then a break for [breakMinutes], repeating until the session ends. */
data class BreakPlan(val workMinutes: Int, val breakMinutes: Int) {
    val hasBreaks: Boolean get() = workMinutes > 0 && breakMinutes > 0

    companion object {
        val NONE = BreakPlan(0, 0)
        val POMODORO = BreakPlan(25, 5)
        val LONG = BreakPlan(50, 10)
    }
}

/** A session that was ended before its planned end. Kept until the user restarts it or dismisses it. */
data class Cancelled(val atMs: Long, val plannedMinutes: Int, val elapsedMinutes: Int, val plan: BreakPlan)

/**
 * A timed focus session with an optional break plan, and the coins it earns. Only times and a
 * coin count are stored, in this app's own preferences on this phone.
 */
object FocusSession {
    /** One coin for every focused minute. */
    const val COINS_PER_MINUTE = 1

    private const val PREFS = "focus"
    private const val WALLET = "wallet"
    private const val KEY_STARTED_AT = "startedAt"
    private const val KEY_ENDS_AT = "endsAt"
    private const val KEY_PLANNED = "plannedMin"
    private const val KEY_WORK = "workMin"
    private const val KEY_BREAK = "breakMin"
    private const val KEY_AWARDED_FOR = "awardedFor"
    private const val KEY_COINS = "coins"
    private const val KEY_CANCELLED_AT = "cancelledAt"
    private const val KEY_CANCELLED_PLANNED = "cancelledPlanned"
    private const val KEY_CANCELLED_ELAPSED = "cancelledElapsed"
    private const val KEY_CANCELLED_WORK = "cancelledWork"
    private const val KEY_CANCELLED_BREAK = "cancelledBreak"

    /** Epoch millis when the running session ends, or 0 when none is running. */
    fun endsAt(ctx: Context): Long {
        val end = prefs(ctx).getLong(KEY_ENDS_AT, 0L)
        return if (end > System.currentTimeMillis()) end else 0L
    }

    fun isActive(ctx: Context): Boolean = endsAt(ctx) > 0L

    fun plan(ctx: Context): BreakPlan {
        val p = prefs(ctx)
        return BreakPlan(p.getInt(KEY_WORK, 0), p.getInt(KEY_BREAK, 0))
    }

    /** True while a break is running inside an active session. Breaks are real breaks: nothing is covered. */
    fun onBreak(ctx: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val end = endsAt(ctx)
        if (end == 0L) return false
        val plan = plan(ctx)
        if (!plan.hasBreaks) return false
        val start = prefs(ctx).getLong(KEY_STARTED_AT, 0L)
        val cycle = (plan.workMinutes + plan.breakMinutes) * 60_000L
        val intoCycle = (nowMs - start).coerceAtLeast(0L) % cycle
        return intoCycle >= plan.workMinutes * 60_000L && nowMs < end
    }

    fun start(ctx: Context, minutes: Int, plan: BreakPlan) {
        settle(ctx)
        val now = System.currentTimeMillis()
        prefs(ctx).edit {
            putLong(KEY_STARTED_AT, now)
            putLong(KEY_ENDS_AT, now + minutes * 60_000L)
            putInt(KEY_PLANNED, minutes)
            putInt(KEY_WORK, plan.workMinutes)
            putInt(KEY_BREAK, plan.breakMinutes)
            remove(KEY_CANCELLED_AT)
        }
    }

    /** Ends the running session early and remembers it, so the app can offer to restart it. */
    fun cancel(ctx: Context, nowMs: Long = System.currentTimeMillis()) {
        if (!isActive(ctx)) return
        val p = prefs(ctx)
        val start = p.getLong(KEY_STARTED_AT, nowMs)
        val elapsed = ((nowMs - start) / 60_000L).toInt().coerceAtLeast(0)
        val planned = p.getInt(KEY_PLANNED, 0)
        val plan = plan(ctx)
        award(ctx, elapsed, start)
        p.edit {
            remove(KEY_ENDS_AT)
            putLong(KEY_CANCELLED_AT, nowMs)
            putInt(KEY_CANCELLED_PLANNED, planned)
            putInt(KEY_CANCELLED_ELAPSED, elapsed)
            putInt(KEY_CANCELLED_WORK, plan.workMinutes)
            putInt(KEY_CANCELLED_BREAK, plan.breakMinutes)
        }
    }

    /**
     * Pays out a session that has run to its planned end. It can be called from anywhere, so a
     * session that finished while the app was closed still earns its coins.
     */
    fun settle(ctx: Context, nowMs: Long = System.currentTimeMillis()) {
        val p = prefs(ctx)
        val end = p.getLong(KEY_ENDS_AT, 0L)
        if (end == 0L || end > nowMs) return
        award(ctx, p.getInt(KEY_PLANNED, 0), p.getLong(KEY_STARTED_AT, 0L))
        p.edit { remove(KEY_ENDS_AT) }
    }

    /** Coins earned so far. */
    fun coins(ctx: Context): Int = wallet(ctx).getInt(KEY_COINS, 0)

    /** Adds the coins for [minutes] of focus, once per session (keyed by its start time). */
    private fun award(ctx: Context, minutes: Int, startedAt: Long) {
        val p = prefs(ctx)
        if (startedAt == 0L || p.getLong(KEY_AWARDED_FOR, 0L) == startedAt) return
        val w = wallet(ctx)
        w.edit { putInt(KEY_COINS, w.getInt(KEY_COINS, 0) + minutes.coerceAtLeast(0) * COINS_PER_MINUTE) }
        p.edit { putLong(KEY_AWARDED_FOR, startedAt) }
    }

    /** The last session that was ended early, or null once it has been restarted or dismissed. */
    fun cancelled(ctx: Context): Cancelled? {
        val p = prefs(ctx)
        val at = p.getLong(KEY_CANCELLED_AT, 0L)
        if (at == 0L) return null
        return Cancelled(
            atMs = at,
            plannedMinutes = p.getInt(KEY_CANCELLED_PLANNED, 0),
            elapsedMinutes = p.getInt(KEY_CANCELLED_ELAPSED, 0),
            plan = BreakPlan(p.getInt(KEY_CANCELLED_WORK, 0), p.getInt(KEY_CANCELLED_BREAK, 0)),
        )
    }

    fun dismissCancelled(ctx: Context) {
        prefs(ctx).edit { remove(KEY_CANCELLED_AT) }
    }

    /** Whether the user has switched Slothie's accessibility blocker on. */
    fun blockerEnabled(ctx: Context): Boolean {
        val expected = ComponentName(ctx, BlockerService::class.java)
        val raw = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return raw.split(':').any { ComponentName.unflattenFromString(it) == expected }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun wallet(ctx: Context) = ctx.getSharedPreferences(WALLET, Context.MODE_PRIVATE)
}
