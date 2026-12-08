package app.slothie.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.slothie.SlothieViewModel
import app.slothie.usage.Profile
import app.slothie.usage.minutesLabel
import java.time.format.TextStyle
import java.util.Locale

/** The review of the whole window: totals, the split between useful and distracting time, and the top apps. */
@Composable
fun WeekInReview(p: Profile, vm: SlothieViewModel) {
    val dayTotals = p.minutes.map { row -> row.sum() }
    val totalMin = dayTotals.sum()
    val perDay = if (p.days > 0) totalMin / p.days else 0.0
    val busiest = dayTotals.indices.maxByOrNull { dayTotals[it] }
    val distractionMin = p.appTotals.entries.filter { vm.catalog.isDistraction(it.key) }.sumOf { it.value }
    val share = if (totalMin > 0) (distractionMin / totalMin * 100).toInt() else 0

    SlothCard {
        SectionTitle("Last ${p.days} days in review")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("Total", minutesLabel(totalMin), "${p.days} days")
            StatTile("Per day", minutesLabel(perDay), "on average")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("Distraction", minutesLabel(distractionMin), "$share% of your time")
            StatTile(
                "Busiest day",
                busiest?.let { minutesLabel(dayTotals[it]) } ?: "-",
                busiest?.let { p.dates[it].dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) },
            )
        }
        SectionTitle("Top apps")
        val top = p.appTotals.entries.sortedByDescending { it.value }.take(5)
        if (top.isEmpty()) Dim("Nothing recorded yet.")
        for ((pkg, mins) in top) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(vm.catalog.label(pkg))
                Dim("${minutesLabel(mins / p.days)} a day")
            }
        }
    }
}
