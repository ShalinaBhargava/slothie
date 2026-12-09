package app.slothie.focus

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import app.slothie.MainActivity
import app.slothie.apps.AppCatalog
import app.slothie.ui.BlockScreen
import app.slothie.ui.SlothieTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * During a focus session, covers any app marked as a distraction with a full-screen block screen.
 * Breaks in a break plan lift the cover; the next work stretch puts it back.
 *
 * It reads only the package name of the app that comes to the front, which Android sends with
 * each window change. It never reads what is on screen, and it does nothing while no session runs.
 */
class BlockerService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val catalog by lazy { AppCatalog(this) }
    private val overlay by lazy { BlockOverlay(this, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) }
    private val home by lazy {
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .map { it.activityInfo.packageName }
            .toSet()
    }
    private var watcher: Job? = null
    /** The app most recently in front, so the cover can be re-applied when a break ends. */
    private var front: String? = null
    /** The blocked app whose current visit has already been counted as an attempt. */
    private var counted: String? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        // The cover is itself a Slothie window, so its events carry this package name. Acting on
        // them would hide the cover, the blocked app would show again, and the two would flicker.
        if (pkg == packageName) return
        front = pkg
        apply(pkg)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        watcher?.cancel()
        overlay.hide()
        scope.cancel()
        super.onDestroy()
    }

    /** Covers [pkg] when a work stretch is running and the app is a distraction; otherwise clears the cover. */
    private fun apply(pkg: String) {
        if (!FocusSession.isActive(this)) {
            overlay.hide()
            counted = null
            return
        }
        if (FocusSession.onBreak(this)) {
            // A break is not the user leaving the app, so `counted` is kept.
            overlay.hide()
            return
        }
        startWatching()
        if (pkg in exempt() || !catalog.isDistraction(pkg)) {
            overlay.hide()
            counted = null
        } else {
            cover(pkg)
        }
    }

    /**
     * Once a second, while a session runs: takes the cover down when the session ends, lifts it for
     * breaks, and puts it back for work stretches. None of those changes produce a window event.
     */
    private fun startWatching() {
        if (watcher?.isActive == true) return
        watcher = scope.launch {
            while (isActive) {
                delay(1_000)
                FocusSession.settle(this@BlockerService)
                if (!FocusSession.isActive(this@BlockerService)) {
                    overlay.hide()
                    break
                }
                front?.let { apply(it) }
            }
        }
    }

    private fun cover(pkg: String) {
        // One attempt per time the user goes to a blocked app; repeats while it stays in front don't count.
        if (counted != pkg) {
            counted = pkg
            if (FocusSession.recordBlockedAttempt(this)) {
                Toast.makeText(this, "Blocked app: -1 coin", Toast.LENGTH_SHORT).show()
            }
        }
        val label = catalog.label(pkg)
        val endsAt = FocusSession.endsAt(this)
        overlay.show(pkg) {
            SlothieTheme {
                BlockScreen(
                    label = label,
                    endsAt = endsAt,
                    onBackToWork = ::goHome,
                    onEndSession = ::endSession,
                )
            }
        }
    }

    private fun goHome() {
        overlay.hide()
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    /**
     * Ends the session from the block screen: records it as cancelled, takes the cover down and
     * opens Slothie, where the restart reminder is shown.
     */
    private fun endSession() {
        FocusSession.cancel(this)
        overlay.hide()
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
    }

    /** Never cover the launcher, the system UI, or the settings screens the user needs to turn the blocker off. */
    private fun exempt(): Set<String> = home + setOf("com.android.settings", "com.android.systemui")
}
