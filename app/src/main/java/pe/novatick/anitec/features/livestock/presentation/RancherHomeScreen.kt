package pe.novatick.anitec.features.livestock.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.novatick.anitec.R
import pe.novatick.anitec.ui.components.RancherHeaderShape
import pe.novatick.anitec.ui.theme.Poppins
import pe.novatick.anitec.ui.theme.PrimaryGreen
import pe.novatick.anitec.ui.theme.PrimaryGreenAccent

@Composable
internal fun RancherHomeScreen(
    profileName: String,
    profileInitials: String,
    livestockContent: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Color.White).verticalScroll(rememberScrollState())) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 180.dp).clip(RancherHeaderShape).background(PrimaryGreenAccent)
                .statusBarsPadding().padding(start = 20.dp, top = 32.dp, end = 20.dp, bottom = 16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.ls_my_farm), fontFamily = Poppins, fontWeight = FontWeight.Bold,
                        fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f), letterSpacing = 1.sp)
                    Spacer(Modifier.height(2.dp))
                    Text(stringResource(R.string.ls_greeting, profileName), fontFamily = Poppins, fontWeight = FontWeight.Bold,
                        fontSize = 28.sp, lineHeight = 32.sp, color = Color.White)
                    Spacer(Modifier.height(2.dp))
                    Text(stringResource(R.string.ls_subtitle), fontFamily = Poppins, fontWeight = FontWeight.Medium,
                        fontSize = 13.sp, color = Color.White.copy(alpha = 0.95f))
                }
                Box(Modifier.size(49.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    Text(profileInitials, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = PrimaryGreen)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            livestockContent()
        }
    }
}
