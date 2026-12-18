package app.slothie.focus

import android.accessibilityservice.AccessibilityService
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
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
 * Without this service, [FocusBlockerService] does the same job from usage access.
 */
class BlockerService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val controller by lazy {
        BlockController(this, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) { performGlobalAction(GLOBAL_ACTION_HOME) }
    }
    private var watcher: Job? = null
    /** The app most recently in front, so the cover can be re-applied when a break ends. */
    private var front: String? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        // The cover is itself a Slothie window, so its events carry this package name. Acting on
        // them would hide the cover, the blocked app would show again, and the two would flicker.
        if (pkg == packageName) return
        front = pkg
        if (FocusSession.isActive(this)) startWatching()
        controller.update(pkg)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        watcher?.cancel()
        controller.hide()
        scope.cancel()
        super.onDestroy()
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
                    controller.hide()
                    break
                }
                front?.let { controller.update(it) }
            }
        }
    }
}
