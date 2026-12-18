package app.slothie.nudge

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import app.slothie.MainActivity
import app.slothie.R
import app.slothie.SlothieApp
import app.slothie.focus.BreakPlan
import app.slothie.focus.FocusSession
import app.slothie.usage.hourLabel
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * A nudge is a notification a few minutes before one of your risk hours. Alarms are inexact on
 * purpose: a window of ten minutes needs no special permission and "a bit before 11 PM" is all a sloth needs.
 */
object NudgeScheduler {
    private const val LEAD_MINUTES = 12L
    private const val WINDOW_MS = 10 * 60_000L

    private fun prefs(c: Context) = c.getSharedPreferences("nudges", Context.MODE_PRIVATE)

    fun enabled(c: Context) = prefs(c).getBoolean("enabled", true)
    fun setEnabled(c: Context, v: Boolean) {
        prefs(c).edit().putBoolean("enabled", v).apply()
        if (v) rearmAll(c) else cancelAll(c)
    }

    /** Remember the hours and (re)arm one alarm per hour. */
    fun schedule(c: Context, hours: List<Int>, chance: Map<Int, Int>, minutes: Map<Int, Int>, apps: Map<Int, String>) {
        val p = prefs(c).edit()
        p.putString("hours", hours.joinToString(","))
        for (h in hours) {
            p.putInt("chance.$h", chance[h] ?: 0)
            p.putInt("minutes.$h", minutes[h] ?: 0)
            p.putString("apps.$h", apps[h] ?: "")
        }
        p.apply()
        cancelAll(c)
        if (enabled(c)) for (h in hours) arm(c, h)
    }

    fun rearmAll(c: Context) {
        val hours = prefs(c).getString("hours", "")!!.split(',').filter { it.isNotBlank() }.map { it.toInt() }
        if (enabled(c)) for (h in hours) arm(c, h)
    }

    fun arm(c: Context, hour: Int) {
        val am = c.getSystemService(AlarmManager::class.java)
        val zone = ZoneId.systemDefault()
        var at = LocalDateTime.now(zone).with(LocalTime.of(hour, 0)).minusMinutes(LEAD_MINUTES)
        if (!at.isAfter(LocalDateTime.now(zone))) at = at.plusDays(1)
        val trigger = at.atZone(zone).toInstant().toEpochMilli()
        am.setWindow(AlarmManager.RTC_WAKEUP, trigger, WINDOW_MS, pending(c, hour))
    }

    fun cancelAll(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        for (h in 0 until 24) am.cancel(pending(c, h))
    }

    private fun pending(c: Context, hour: Int): PendingIntent {
        val i = Intent(c, NudgeReceiver::class.java).putExtra("hour", hour)
        return PendingIntent.getBroadcast(c, 100 + hour, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun describe(c: Context, hour: Int): Triple<Int, Int, String> {
        val p = prefs(c)
        return Triple(p.getInt("chance.$hour", 0), p.getInt("minutes.$hour", 0), p.getString("apps.$hour", "") ?: "")
    }
}

class NudgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val hour = intent.getIntExtra("hour", -1)
        if (hour < 0) return
        val (chance, minutes, apps) = NudgeScheduler.describe(context, hour)
        val nm = context.getSystemService(NotificationManager::class.java)
        val open = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = buildString {
            append("You are on the phone at this hour on $chance% of days, usually about $minutes min")
            if (apps.isNotBlank()) append(", mostly $apps")
            append(". Want to start a focus session?")
        }
        val n = NotificationCompat.Builder(context, SlothieApp.CHANNEL_NUDGES)
            .setSmallIcon(R.drawable.ic_sloth_small)
            .setContentTitle("Your ${hourLabel(hour)} slump starts soon")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .addAction(0, "Focus 25 min", focusAction(context, hour, 25, code = 300 + hour))
            .addAction(0, "Focus 50 min", focusAction(context, hour, 50, code = 400 + hour))
            .setAutoCancel(true)
            .build()
        nm.notify(1000 + hour, n)
        // Same time tomorrow.
        NudgeScheduler.arm(context, hour)
    }
}

/** One-tap action on a nudge: a focus session of [minutes], starting from the nudge's hour. */
private fun focusAction(c: Context, hour: Int, minutes: Int, code: Int): PendingIntent {
    val i = Intent(c, FocusStartReceiver::class.java).putExtra("minutes", minutes).putExtra("hour", hour)
    return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

/** Starts a focus session from a nudge's action, clears that nudge and opens Slothie to show it. */
class FocusStartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val minutes = intent.getIntExtra("minutes", 25).coerceIn(15, 360)
        FocusSession.start(context, minutes, BreakPlan.NONE)
        context.getSystemService(NotificationManager::class.java).cancel(1000 + intent.getIntExtra("hour", 0))
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) NudgeScheduler.rearmAll(context)
    }
}
