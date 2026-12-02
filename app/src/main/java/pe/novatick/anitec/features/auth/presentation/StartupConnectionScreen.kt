package pe.novatick.anitec.features.auth.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import pe.novatick.anitec.R
import pe.novatick.anitec.features.auth.domain.AuthProblem
import pe.novatick.anitec.ui.components.CurvedHeaderShape
import pe.novatick.anitec.ui.theme.*

@Composable
internal fun StartupConnectionScreen(problem: AuthProblem?, retry: () -> Unit) {
    var prolonged by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(2_000); prolonged = true }
    if (!prolonged && problem == null) {
        Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = PrimaryGreen)
        }
        return
    }
    AuthViewport {
        Box(
            Modifier.fillMaxWidth().clip(CurvedHeaderShape).background(PrimaryGreenAccent)
                .statusBarsPadding().padding(vertical = 32.dp, horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("ANITEC", color = Color.White, fontFamily = Poppins, fontWeight = FontWeight.ExtraBold, fontSize = 42.sp)
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Image(painterResource(R.drawable.startup_cloud_server), null,
                Modifier.widthIn(max = 180.dp).fillMaxWidth(.64f).aspectRatio(1f))
            Text(stringResource(if (problem == null) R.string.startup_title else R.string.startup_error_title),
                color = NeutralDark, fontFamily = Poppins, fontWeight = FontWeight.Bold,
                fontSize = 24.sp, lineHeight = 30.sp, textAlign = TextAlign.Center)
            val message = when (problem) {
                null -> R.string.startup_connecting
                AuthProblem.NETWORK -> R.string.startup_network_error
                else -> R.string.startup_server_error
            }
            Text(stringResource(message), color = NeutralDark, fontFamily = Poppins, textAlign = TextAlign.Center)
            if (problem == null) {
                Text(stringResource(R.string.startup_cold_hint), color = NeutralGrayDark,
                    fontFamily = Poppins, textAlign = TextAlign.Center)
                CircularProgressIndicator(Modifier.size(28.dp), color = PrimaryGreen, strokeWidth = 3.dp)
                Text(stringResource(R.string.startup_thanks),
                    Modifier.fillMaxWidth().background(PrimaryGreenLight, RoundedCornerShape(14.dp)).padding(12.dp),
                    color = NeutralDark, fontFamily = Poppins, textAlign = TextAlign.Center)
            } else {
                Button(onClick = retry, colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)) {
                    Text(stringResource(R.string.ls_retry), fontFamily = Poppins, color = Color.White)
                }
            }
            Text(stringResource(R.string.startup_footer), color = NeutralGrayDark, fontFamily = Poppins,
                fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}
