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
import pe.novatick.anitec.ui.theme.Poppins
import pe.novatick.anitec.ui.theme.PrimaryGreenAccent

private val StartupGreen = Color(0xFF009F65)
private val StartupText = Color(0xFF53635A)
private val StartupMint = Color(0xFFE7F7EF)

@Composable
internal fun StartupConnectionScreen(problem: AuthProblem?, retry: () -> Unit) {
    var prolonged by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(2_000); prolonged = true }
    if (!prolonged && problem == null) {
        Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = PrimaryGreenAccent, trackColor = StartupMint)
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().navigationBarsPadding()) {
        val viewportHeight = maxHeight
        AuthViewport {
            Column(
                Modifier.fillMaxWidth().heightIn(min = viewportHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.fillMaxWidth().clip(CurvedHeaderShape).background(PrimaryGreenAccent)
                        .statusBarsPadding().padding(vertical = 32.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("ANITEC", color = Color.White, fontFamily = Poppins,
                        fontWeight = FontWeight.ExtraBold, fontSize = 42.sp)
                }
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Image(
                        painterResource(R.drawable.startup_cloud_server), null,
                        Modifier.widthIn(max = 212.dp).fillMaxWidth(.65f).aspectRatio(1f),
                    )
                    Text(stringResource(if (problem == null) R.string.startup_title else R.string.startup_error_title),
                        color = StartupGreen, fontFamily = Poppins, fontWeight = FontWeight.SemiBold,
                        fontSize = 24.sp, lineHeight = 30.sp, textAlign = TextAlign.Center)
                    val message = when (problem) {
                        null -> R.string.startup_connecting
                        AuthProblem.NETWORK -> R.string.startup_network_error
                        else -> R.string.startup_server_error
                    }
                    Text(stringResource(message), color = StartupText, fontFamily = Poppins,
                        fontSize = 16.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
                    if (problem == null) {
                        CircularProgressIndicator(
                            Modifier.size(32.dp), color = PrimaryGreenAccent,
                            trackColor = StartupMint, strokeWidth = 3.dp,
                        )
                        Text(stringResource(R.string.startup_cold_hint), color = StartupText,
                            fontFamily = Poppins, fontSize = 14.sp, lineHeight = 22.sp,
                            textAlign = TextAlign.Center)
                        Text(stringResource(R.string.startup_thanks),
                            Modifier.background(StartupMint, RoundedCornerShape(14.dp))
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            color = StartupGreen, fontFamily = Poppins, fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
                    } else {
                        Button(onClick = retry, colors = ButtonDefaults.buttonColors(containerColor = StartupGreen)) {
                            Text(stringResource(R.string.ls_retry), fontFamily = Poppins, color = Color.White)
                        }
                    }
                }
                Spacer(Modifier.height(32.dp))
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.startup_footer),
                    Modifier.padding(start = 24.dp, end = 24.dp, bottom = 20.dp),
                    color = StartupText, fontFamily = Poppins, fontSize = 12.sp,
                    lineHeight = 18.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
