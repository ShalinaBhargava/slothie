package app.slothie.focus

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.slothie.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/**
 * Runs the blocker for a focus session when accessibility is off: reads the app in front from
 * usage access and covers distractions with an overlay window. It does nothing while the
 * accessibility service is on, since that service covers the apps itself, and it stops on its
 * own when the session ends.
 *
 * Type `specialUse`: the blocker has to keep running for the whole session, which no other
 * foreground service type allows.
 */
class FocusBlockerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loop: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must be called promptly after the start request.
        promote()
        if (loop?.isActive != true) loop = scope.launch { watch() }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun watch() {
        val controller = BlockController(this, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) { goHome() }
        val foreground = UsageForeground(this)
        try {
            while (true) {
                FocusSession.settle(this)
                if (!FocusSession.isActive(this)) break
                if (BlockerStatus.mode(this) == BlockerMode.UsageAccess) {
                    val front = withContext(Dispatchers.IO) { foreground.current(System.currentTimeMillis()) }
                    controller.update(front)
                } else {
                    controller.hide()
                }
                delay(POLL_MS)
            }
        } finally {
            controller.hide()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun promote() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Focus session", NotificationManager.IMPORTANCE_LOW),
        )
        val until = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(FocusSession.endsAt(this)))
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sloth_small)
            .setContentTitle("Focusing")
            .setContentText("Distracting apps are covered until $until")
            .setOngoing(true)
            .setSilent(true)
            .build()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            },
        )
    }

    companion object {
        private const val CHANNEL_ID = "focus_session"
        private const val NOTIFICATION_ID = 2001
        /** How often the front app is checked. A blocked app can show for about this long first. */
        private const val POLL_MS = 700L

        /** Starts the blocker. Android refuses this from some background contexts; the caller decides what to do then. */
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, FocusBlockerService::class.java))
        }
    }
}
