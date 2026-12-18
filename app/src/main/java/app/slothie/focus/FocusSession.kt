package app.slothie.focus

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.util.Log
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
 * A timed focus session with an optional break plan, and the coins it moves. Only times and a
 * coin balance are stored, in this app's own preferences on this phone.
 */
object FocusSession {
    /** Every install starts with this many coins. */
    const val START_COINS = 100
    /** Ending a session early costs this many coins. */
    const val CANCEL_PENALTY = 10
    /** A completed session earns one coin per this many planned minutes. */
    const val MINUTES_PER_COIN = 5
    /** Every this-many attempts to open a blocked app costs one coin. */
    const val ATTEMPTS_PER_COIN_LOST = 3

    /** Bumped when the coin rules change; an older balance is reset to [START_COINS] once. */
    private const val RULES_VERSION = 2

    private const val PREFS = "focus"
    private const val WALLET = "wallet"
    private const val KEY_STARTED_AT = "startedAt"
    private const val KEY_ENDS_AT = "endsAt"
    private const val KEY_PLANNED = "plannedMin"
    private const val KEY_WORK = "workMin"
    private const val KEY_BREAK = "breakMin"
    private const val KEY_AWARDED_FOR = "awardedFor"
    private const val KEY_CANCELLED_AT = "cancelledAt"
    private const val KEY_CANCELLED_PLANNED = "cancelledPlanned"
    private const val KEY_CANCELLED_ELAPSED = "cancelledElapsed"
    private const val KEY_CANCELLED_WORK = "cancelledWork"
    private const val KEY_CANCELLED_BREAK = "cancelledBreak"
    private const val KEY_COINS = "coins"
    private const val KEY_ATTEMPTS = "blockedAttempts"
    private const val KEY_RULES_VERSION = "rulesVersion"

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
        startBlocker(ctx)
    }

    /**
     * Starts the usage-access blocker for the session. Android can refuse a foreground service
     * started from a background context, such as a nudge's action; then the session simply runs
     * without it until Slothie is opened and the session is started again.
     */
    private fun startBlocker(ctx: Context) {
        try {
            FocusBlockerService.start(ctx)
        } catch (e: RuntimeException) {
            Log.w("SlothieBlocker", "Could not start the blocker service", e)
        }
    }

    /** Ends the running session early: costs [CANCEL_PENALTY] coins and is remembered for a restart. */
    fun cancel(ctx: Context, nowMs: Long = System.currentTimeMillis()) {
        if (!isActive(ctx)) return
        val p = prefs(ctx)
        val start = p.getLong(KEY_STARTED_AT, nowMs)
        val elapsed = ((nowMs - start) / 60_000L).toInt().coerceAtLeast(0)
        val planned = p.getInt(KEY_PLANNED, 0)
        val plan = plan(ctx)
        adjust(ctx, -CANCEL_PENALTY)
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
     * Pays out a session that has run to its planned end: one coin per [MINUTES_PER_COIN] planned
     * minutes, once per session. It can be called from anywhere, so a session that finished while
     * the app was closed still pays out.
     */
    fun settle(ctx: Context, nowMs: Long = System.currentTimeMillis()) {
        val p = prefs(ctx)
        val end = p.getLong(KEY_ENDS_AT, 0L)
        if (end == 0L || end > nowMs) return
        val startedAt = p.getLong(KEY_STARTED_AT, 0L)
        if (p.getLong(KEY_AWARDED_FOR, 0L) != startedAt) {
            adjust(ctx, p.getInt(KEY_PLANNED, 0) / MINUTES_PER_COIN)
            p.edit { putLong(KEY_AWARDED_FOR, startedAt) }
        }
        p.edit { remove(KEY_ENDS_AT) }
    }

    /** Coins in the balance. Every install starts at [START_COINS]. */
    fun coins(ctx: Context): Int {
        ensureWallet(ctx)
        return wallet(ctx).getInt(KEY_COINS, START_COINS)
    }

    /**
     * Counts one attempt to open a blocked app. Every [ATTEMPTS_PER_COIN_LOST] attempts takes a coin.
     * Returns true when this attempt took one.
     */
    fun recordBlockedAttempt(ctx: Context): Boolean {
        ensureWallet(ctx)
        val w = wallet(ctx)
        val attempts = w.getInt(KEY_ATTEMPTS, 0) + 1
        w.edit { putInt(KEY_ATTEMPTS, attempts) }
        if (attempts % ATTEMPTS_PER_COIN_LOST != 0) return false
        adjust(ctx, -1)
        return true
    }

    /** Gives an install that still has an older balance the [START_COINS] start, once. */
    private fun ensureWallet(ctx: Context) {
        val w = wallet(ctx)
        if (w.getInt(KEY_RULES_VERSION, 0) < RULES_VERSION) {
            w.edit {
                putInt(KEY_COINS, START_COINS)
                putInt(KEY_RULES_VERSION, RULES_VERSION)
            }
        }
    }

    /** Moves the balance by [delta], never below zero. */
    private fun adjust(ctx: Context, delta: Int) {
        ensureWallet(ctx)
        val w = wallet(ctx)
        val next = (w.getInt(KEY_COINS, START_COINS) + delta).coerceAtLeast(0)
        w.edit { putInt(KEY_COINS, next) }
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
