package pe.novatick.anitec.auth

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import pe.novatick.anitec.R
import pe.novatick.anitec.features.auth.domain.AuthProblem
import pe.novatick.anitec.features.auth.presentation.StartupConnectionScreen
import pe.novatick.anitec.ui.components.WithGreenStatusBar
import pe.novatick.anitec.ui.theme.AniTecTheme

class StartupConnectionUiTest {
    @get:Rule val compose = createComposeRule()
    private val args get() = InstrumentationRegistry.getArguments()
    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test fun delayErrorAndRetryCanBeReviewedWithoutNetwork() {
        val manual = args.getString("manualStartupReview") == "true"
        var problem by mutableStateOf<AuthProblem?>(null)
        var finish by mutableStateOf(false)
        compose.setContent {
            val activity = LocalActivity.current as? ComponentActivity
            LaunchedEffect(activity) { activity?.enableEdgeToEdge() }
            AniTecTheme {
                WithGreenStatusBar {
                    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                        Box(Modifier.weight(1f)) { StartupConnectionScreen(problem) { problem = null } }
                        if (manual) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                TextButton({ problem = AuthProblem.NETWORK }) { Text("Sin conexión") }
                                TextButton({ problem = AuthProblem.SERVER }) { Text("Servidor") }
                                TextButton({ finish = true }) { Text("Finalizar") }
                            }
                        }
                    }
                }
            }
        }
        compose.onNodeWithText(text(R.string.startup_title)).assertDoesNotExist()
        compose.mainClock.advanceTimeBy(2_050)
        compose.onNodeWithText(text(R.string.startup_title)).assertExists()
        if (manual) {
            compose.waitUntil(600_000) { finish }
        } else {
            compose.runOnIdle { problem = AuthProblem.NETWORK }
            compose.onNodeWithText(text(R.string.startup_network_error)).assertExists()
            compose.runOnIdle { problem = AuthProblem.SERVER }
            compose.onNodeWithText(text(R.string.startup_server_error)).assertExists()
            compose.onNodeWithText(text(R.string.ls_retry)).performScrollTo().performClick()
            compose.onNodeWithText(text(R.string.startup_title)).assertExists()
        }
    }
}
