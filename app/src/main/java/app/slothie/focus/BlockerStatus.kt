package app.slothie.focus

import android.app.AppOpsManager
import android.content.Context
import android.os.Process
import android.provider.Settings

/** How the blocker watches the app in front. Accessibility wins when it is on; otherwise usage access and an overlay. */
enum class BlockerMode { Accessibility, UsageAccess, None }

object BlockerStatus {
    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
            AppOpsManager.MODE_ALLOWED
    }

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun mode(context: Context): BlockerMode = when {
        FocusSession.blockerEnabled(context) -> BlockerMode.Accessibility
        hasUsageAccess(context) && canDrawOverlays(context) -> BlockerMode.UsageAccess
        else -> BlockerMode.None
    }
}
