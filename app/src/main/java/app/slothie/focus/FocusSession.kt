package app.slothie.focus

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.core.content.edit

/**
 * A timed focus session. The only thing stored is when it ends, in this app's own preferences.
 */
object FocusSession {
    private const val PREFS = "focus"
    private const val KEY_ENDS_AT = "endsAt"

    /** Epoch millis when the running session ends, or 0 when none is running. */
    fun endsAt(ctx: Context): Long {
        val end = prefs(ctx).getLong(KEY_ENDS_AT, 0L)
        return if (end > System.currentTimeMillis()) end else 0L
    }

    fun isActive(ctx: Context): Boolean = endsAt(ctx) > 0L

    fun start(ctx: Context, minutes: Int) {
        prefs(ctx).edit { putLong(KEY_ENDS_AT, System.currentTimeMillis() + minutes * 60_000L) }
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
