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

/**
 * A timed focus session with an optional break plan. Only its times are stored, in this app's
 * own preferences on this phone.
 */
object FocusSession {
    private const val PREFS = "focus"
    private const val KEY_STARTED_AT = "startedAt"
    private const val KEY_ENDS_AT = "endsAt"
    private const val KEY_WORK = "workMin"
    private const val KEY_BREAK = "breakMin"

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
        val now = System.currentTimeMillis()
        prefs(ctx).edit {
            putLong(KEY_STARTED_AT, now)
            putLong(KEY_ENDS_AT, now + minutes * 60_000L)
            putInt(KEY_WORK, plan.workMinutes)
            putInt(KEY_BREAK, plan.breakMinutes)
        }
    }

    fun end(ctx: Context) {
        prefs(ctx).edit { remove(KEY_ENDS_AT) }
    }

    /** Whether the user has switched Slothie's accessibility blocker on. */
    fun blockerEnabled(ctx: Context): Boolean {
        val expected = ComponentName(ctx, BlockerService::class.java)
        val raw = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return raw.split(':').any { ComponentName.unflattenFromString(it) == expected }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
