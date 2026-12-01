package pe.novatick.anitec.features.linking.presentation

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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

internal data class VisitStatusStyle(
 val label: Int, val dot: Color, val halo: Color, val fill: Color, val ink: Color, val icon: Int,
)

internal fun VisitDisplayStatus.style(): VisitStatusStyle = when (this) {
 VisitDisplayStatus.SCHEDULED -> VisitStatusStyle(R.string.vis_pending, Color(0xFFE8CF32), Color(0xFFFFFBE6), Color(0xFFFFEB9C), Color(0xFF806000), R.drawable.visit_clock_official)
 VisitDisplayStatus.COMPLETED -> VisitStatusStyle(R.string.lk_visit_completed, Color(0xFF10B981), Color(0xFFE7F7EF), Color(0xFFCEF2DA), Color(0xFF087443), R.drawable.visit_status_check)
 VisitDisplayStatus.OVERDUE -> VisitStatusStyle(R.string.vis_overdue, Color(0xFFEF5350), Color(0xFFFDEEEE), Color(0xFFFFD2D2), Color(0xFFB52D35), R.drawable.visit_status_warning)
 VisitDisplayStatus.CANCELLED -> neutralVisitStyle(R.string.lk_visit_cancelled)
 VisitDisplayStatus.UNKNOWN -> neutralVisitStyle(R.string.vis_status_unavailable)
}

private fun neutralVisitStyle(label: Int) = VisitStatusStyle(
 label, Color(0xFF697888), Color(0xFFF1F3F5), Color(0xFFE5EAF0), Color(0xFF455363), R.drawable.visit_status_warning,
)

@Composable
internal fun VisitStatusDot(state: VisitDisplayStatus) {
 val style = state.style()
 val label = stringResource(style.label)
 Box(
  Modifier.size(15.dp)
   .background(style.halo, CircleShape).padding(4.dp).background(style.dot, CircleShape)
   .semantics { stateDescription = label },
 )
}

@Composable
internal fun VisitStatusStrip(state: VisitDisplayStatus) {
 val style = state.style()
 Surface(
  modifier = Modifier.fillMaxWidth().testTag("visit_status_strip"),
  shape = RoundedCornerShape(10.dp),
  color = style.fill,
 ) {
  Row(
   Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
   horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
   verticalAlignment = Alignment.CenterVertically,
  ) {
   Icon(painterResource(style.icon), null, Modifier.size(13.dp), tint = style.ink)
   LsText(stringResource(style.label), size = 11, bold = true, color = style.ink)
  }
 }
}
