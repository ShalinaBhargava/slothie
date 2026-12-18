package app.slothie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Shown over a distraction app during a focus session. */
@Composable
fun BlockScreen(label: String, endsAt: Long, onBackToWork: () -> Unit, onEndSession: () -> Unit) {
    val until = Instant.ofEpochMilli(endsAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a"))
    Box(Modifier.fillMaxSize().background(Palette.bg).padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Sloth(Mood.Alarmed, Modifier.size(160.dp))
            Text("Put it down for a bit.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "$label is on your distraction list, and your focus session runs until $until.",
                style = MaterialTheme.typography.bodyLarge,
                color = Palette.textDim,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onBackToWork) { Text("Back to work") }
            TextButton(onClick = onEndSession) { Text("End focus session") }
        }
    }
}
