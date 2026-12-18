package app.slothie.focus

import android.content.Context
import android.content.Intent
import android.view.WindowManager
import android.widget.Toast
import app.slothie.MainActivity
import app.slothie.apps.AppCatalog
import app.slothie.ui.BlockScreen
import app.slothie.ui.SlothieTheme

/**
 * Decides when the block screen is up and counts each visit to a blocked app. Both ways of
 * watching the app in front feed it: the accessibility service (window events) and
 * [FocusBlockerService] (usage events), for phones where accessibility is switched off.
 */
class BlockController(
    private val context: Context,
    windowType: Int,
    private val goHome: () -> Unit,
) {
    private val overlay = BlockOverlay(context, windowType)
    private val catalog by lazy { AppCatalog(context) }
    private val home by lazy {
        context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .map { it.activityInfo.packageName }
            .toSet()
    }
    /** The blocked app whose current visit has already been counted as an attempt. */
    private var counted: String? = null

    /** [pkg] is the app now in front, or null when it isn't known. */
    fun update(pkg: String?) {
        if (!FocusSession.isActive(context)) return hide()
        // A break is not the user leaving the app, so `counted` is kept.
        if (FocusSession.onBreak(context)) return overlay.hide()
        if (pkg == null || pkg in exempt() || !catalog.isDistraction(pkg)) {
            overlay.hide()
            counted = null
        } else {
            cover(pkg)
        }
    }

    fun hide() {
        overlay.hide()
        counted = null
    }

    private fun cover(pkg: String) {
        // One attempt per time the user goes to a blocked app; repeats while it stays in front don't count.
        if (counted != pkg) {
            counted = pkg
            if (FocusSession.recordBlockedAttempt(context)) {
                Toast.makeText(context, "Blocked app: -1 coin", Toast.LENGTH_SHORT).show()
            }
        }
        val label = catalog.label(pkg)
        val endsAt = FocusSession.endsAt(context)
        overlay.show(pkg) {
            SlothieTheme {
                BlockScreen(
                    label = label,
                    endsAt = endsAt,
                    onBackToWork = { overlay.hide(); goHome() },
                    onEndSession = ::endSession,
                )
            }
        }
    }

    /**
     * Ends the session from the block screen: records it as cancelled, takes the cover down and
     * opens Slothie, where the restart reminder is shown.
     */
    private fun endSession() {
        FocusSession.cancel(context)
        overlay.hide()
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
    }

    /** Never cover the launcher, the system UI, or the settings screens the user needs to turn the blocker off. */
    private fun exempt(): Set<String> = home + setOf("com.android.settings", "com.android.systemui")
}
