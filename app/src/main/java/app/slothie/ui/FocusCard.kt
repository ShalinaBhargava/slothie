package app.slothie.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.slothie.SlothieViewModel
import app.slothie.UiState
import app.slothie.focus.BlockerMode
import app.slothie.focus.BreakPlan
import app.slothie.focus.Cancelled
import app.slothie.focus.FocusSession
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** Same range and snapping as Kumo's length slider: 15 minutes to 6 hours, in steps of 5. */
private const val MIN_MINUTES = 15
private const val MAX_MINUTES = 360
private const val STEP_MINUTES = 5

private val BREAKS = listOf("No breaks" to BreakPlan.NONE, "25 on, 5 off" to BreakPlan.POMODORO, "50 on, 10 off" to BreakPlan.LONG)

private fun focusLength(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

private fun clockTime(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a"))

@Composable
fun FocusCard(ui: UiState, vm: SlothieViewModel) {
    val ctx = LocalContext.current
    var minutes by rememberSaveable { mutableIntStateOf(25) }
    var breakIndex by remember { mutableIntStateOf(0) }
    SlothCard {
        SectionTitle("Focus session")
        Dim(
            "1 coin per ${FocusSession.MINUTES_PER_COIN} focused minutes. Ending a session early costs " +
                "${FocusSession.CANCEL_PENALTY} coins. Every ${FocusSession.ATTEMPTS_PER_COIN_LOST} attempts to open a blocked app cost 1 coin.",
        )
        ui.cancelled?.takeIf { ui.focusEndsAt == 0L }?.let { CancelledNotice(it, vm) }
        when {
            ui.focusEndsAt > 0L -> {
                Dim("Focusing until ${clockTime(ui.focusEndsAt)}. Apps you marked as distractions are covered until then, apart from breaks.")
                OutlinedButton(onClick = { vm.endFocus() }) { Text("End focus") }
            }
            ui.blocker == BlockerMode.None -> {
                Dim("Allow two things once, and I will cover distracting apps while you focus. It only reads which app is in front.")
                if (!ui.hasUsageAccess) {
                    Button(onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) { Text("Allow usage access") }
                }
                if (!ui.canDrawOverlay) {
                    Button(onClick = {
                        ctx.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }) { Text("Display over other apps") }
                }
            }
            else -> {
                Text(focusLength(minutes), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                Slider(
                    value = minutes.toFloat(),
                    onValueChange = { minutes = ((it / STEP_MINUTES).roundToInt() * STEP_MINUTES).coerceIn(MIN_MINUTES, MAX_MINUTES) },
                    valueRange = MIN_MINUTES.toFloat()..MAX_MINUTES.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                )
                Dim("Breaks")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BREAKS.forEachIndexed { i, (label, _) ->
                        Choice(label, selected = breakIndex == i, modifier = Modifier.weight(1f)) { breakIndex = i }
                    }
                }
                Dim("During a break, every app is fine. Nothing is covered until the next work stretch starts.")
                Button(onClick = {
                    vm.startFocus(minutes, BREAKS[breakIndex].second)
                }) { Text("Start ${focusLength(minutes)}") }
            }
        }
    }
}

/** Reminder after a session was ended early: shows how far it got and offers to start it again. */
@Composable
private fun CancelledNotice(c: Cancelled, vm: SlothieViewModel) {
    Text(
        "Session cancelled at ${clockTime(c.atMs)}",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = Palette.ochre,
    )
    Dim("You got ${focusLength(c.elapsedMinutes)} of ${focusLength(c.plannedMinutes)} done. Want to restart it?")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { vm.restartCancelled() }) { Text("Restart ${focusLength(c.plannedMinutes)}") }
        OutlinedButton(onClick = { vm.dismissCancelled() }) { Text("Dismiss") }
    }
}

@Composable
private fun RowScope.Choice(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    if (selected) {
        FilledTonalButton(onClick = onClick, modifier = modifier) { Text(label, maxLines = 1) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) { Text(label, maxLines = 1) }
    }
}
