package app.slothie.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.slothie.SlothieViewModel
import app.slothie.UiState
import app.slothie.focus.BreakPlan
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val LENGTHS = listOf(15 to "15 min", 25 to "25 min", 50 to "50 min", 90 to "90 min", 120 to "2 hours")
private val BREAKS = listOf("No breaks" to BreakPlan.NONE, "25 on, 5 off" to BreakPlan.POMODORO, "50 on, 10 off" to BreakPlan.LONG)

@Composable
fun FocusCard(ui: UiState, vm: SlothieViewModel) {
    val ctx = LocalContext.current
    var lengthIndex by remember { mutableIntStateOf(1) }
    var breakIndex by remember { mutableIntStateOf(0) }
    SlothCard {
        SectionTitle("Focus session")
        when {
            ui.focusEndsAt > 0L -> {
                val until = Instant.ofEpochMilli(ui.focusEndsAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a"))
                Dim("Focusing until $until. Apps you marked as distractions are covered until then, apart from breaks.")
                OutlinedButton(onClick = { vm.endFocus() }) { Text("End focus") }
            }
            !ui.blockerOn -> {
                Dim("Turn on the blocker once, and I will cover distracting apps while you focus. It only reads which app is in front.")
                Button(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Turn on the blocker") }
            }
            else -> {
                Dim("Length")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LENGTHS.take(3).forEachIndexed { i, (_, label) ->
                        Choice(label, selected = lengthIndex == i, modifier = Modifier.weight(1f)) { lengthIndex = i }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LENGTHS.drop(3).forEachIndexed { j, (_, label) ->
                        val i = j + 3
                        Choice(label, selected = lengthIndex == i, modifier = Modifier.weight(1f)) { lengthIndex = i }
                    }
                }
                Dim("Breaks")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BREAKS.forEachIndexed { i, (label, _) ->
                        Choice(label, selected = breakIndex == i, modifier = Modifier.weight(1f)) { breakIndex = i }
                    }
                }
                Dim("During a break, every app is fine. Nothing is covered until the next work stretch starts.")
                Button(onClick = {
                    vm.startFocus(LENGTHS[lengthIndex].first, BREAKS[breakIndex].second)
                }) { Text("Start ${LENGTHS[lengthIndex].second}") }
            }
        }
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
