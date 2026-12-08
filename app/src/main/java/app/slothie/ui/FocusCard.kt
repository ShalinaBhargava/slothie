package app.slothie.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.slothie.SlothieViewModel
import app.slothie.UiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun FocusCard(ui: UiState, vm: SlothieViewModel) {
    val ctx = LocalContext.current
    SlothCard {
        SectionTitle("Focus session")
        when {
            ui.focusEndsAt > 0L -> {
                val until = Instant.ofEpochMilli(ui.focusEndsAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a"))
                Dim("Focusing until $until. Apps you marked as distractions are covered until then.")
                OutlinedButton(onClick = { vm.endFocus() }) { Text("End focus") }
            }
            !ui.blockerOn -> {
                Dim("Turn on the blocker once, and I will cover distracting apps while you focus. It only reads which app is in front.")
                Button(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Turn on the blocker") }
            }
            else -> {
                Dim("Pick a length. Apps you marked as distractions get covered until it ends.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { vm.startFocus(25) }) { Text("25 min") }
                    FilledTonalButton(onClick = { vm.startFocus(50) }) { Text("50 min") }
                }
            }
        }
    }
}
