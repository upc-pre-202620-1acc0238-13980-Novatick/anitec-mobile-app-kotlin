package pe.novatick.anitec.features.linking.presentation

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pe.novatick.anitec.R
import pe.novatick.anitec.features.linking.domain.*
import pe.novatick.anitec.features.livestock.presentation.LsText

// Re-evaluate on arrival at a scheduled instant and on clock changes while a future visit is visible.
@Composable
internal fun rememberVisitClock(appointments: List<HomeVisit>): Long {
 var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
 DisposableEffect(appointments) {
  val handler = Handler(Looper.getMainLooper())
  val update = object : Runnable {
   override fun run() {
    val sample = System.currentTimeMillis()
    now = sample
    val next = appointments.asSequence().filter { it.displayStatus(sample) == VisitDisplayStatus.SCHEDULED }
     .minOfOrNull { it.time }
    if (next != null) handler.postDelayed(this, (next - sample).coerceIn(1L, 60_000L))
   }
  }
  update.run()
  onDispose { handler.removeCallbacks(update) }
 }
 return now
}

internal data class VisitStatusStyle(val label: Int, val icon: Int, val foreground: Color, val background: Color)

internal fun VisitDisplayStatus.style(): VisitStatusStyle = when (this) {
 VisitDisplayStatus.SCHEDULED -> VisitStatusStyle(R.string.lk_visit_scheduled, R.drawable.ic_clock, Color(0xFF7A4900), Color(0xFFFFF1D6))
 VisitDisplayStatus.COMPLETED -> VisitStatusStyle(R.string.lk_visit_completed, R.drawable.visit_check, Color(0xFF13663F), Color(0xFFE3F5E9))
 VisitDisplayStatus.OVERDUE -> VisitStatusStyle(R.string.vis_overdue, R.drawable.ic_warning, Color(0xFF96343A), Color(0xFFFFE8E8))
 VisitDisplayStatus.CANCELLED -> VisitStatusStyle(R.string.lk_visit_cancelled, R.drawable.ic_warning, Color(0xFF4F5967), Color(0xFFEDF0F4))
 VisitDisplayStatus.UNKNOWN -> VisitStatusStyle(R.string.vis_status_unavailable, R.drawable.ic_warning, Color(0xFF4F5967), Color(0xFFEDF0F4))
}

@Composable
internal fun VisitStatusBadge(state: VisitDisplayStatus) {
 val style = state.style()
 Row(
  Modifier.background(style.background, RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
  verticalAlignment = Alignment.CenterVertically,
  horizontalArrangement = Arrangement.spacedBy(4.dp),
 ) {
  Icon(painterResource(style.icon), null, Modifier.size(12.dp), tint = style.foreground)
  LsText(stringResource(style.label), size = 10, bold = true, color = style.foreground)
 }
}
