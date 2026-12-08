package app.slothie.focus

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        evaluate(pkg)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        watcher?.cancel()
        overlay.hide()
        scope.cancel()
        super.onDestroy()
    }

    /** Covers [pkg] if a session is running and the app is a distraction; otherwise clears the cover. */
    private fun evaluate(pkg: String) {
        if (!FocusSession.isActive(this)) {
            overlay.hide()
            return
        }
        startWatching()
        if (pkg in exempt() || !catalog.isDistraction(pkg)) overlay.hide() else cover(pkg)
    }

    /** Takes the cover down when the session ends, even if no window changes happen after that. */
    private fun startWatching() {
        if (watcher?.isActive == true) return
        watcher = scope.launch {
            while (isActive) {
                delay(1_000)
                if (!FocusSession.isActive(this@BlockerService)) {
                    overlay.hide()
                    break
                }
            }
        }
    }

    private fun cover(pkg: String) {
        val label = catalog.label(pkg)
        val endsAt = FocusSession.endsAt(this)
        overlay.show(pkg) {
            SlothieTheme {
                BlockScreen(label = label, endsAt = endsAt, onBackToWork = ::goHome)
            }
        }
    }

    private fun goHome() {
        overlay.hide()
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    /** Never cover Slothie itself, the launcher, or the settings screens the user needs to turn the blocker off. */
    private fun exempt(): Set<String> = home + setOf(packageName, "com.android.settings", "com.android.systemui")
}
