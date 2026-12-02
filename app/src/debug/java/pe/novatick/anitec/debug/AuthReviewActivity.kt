package pe.novatick.anitec.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import pe.novatick.anitec.features.auth.domain.AuthProblem
import pe.novatick.anitec.features.auth.presentation.RegistrationUiState
import pe.novatick.anitec.features.auth.presentation.StartupConnectionScreen
import pe.novatick.anitec.features.auth.presentation.VerifyEmailScreen
import pe.novatick.anitec.ui.components.WithGreenStatusBar
import pe.novatick.anitec.ui.theme.AniTecTheme

/** Offline QA surfaces without an account, repository or email. Only the debug APK contains this activity. */
class AuthReviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val review = intent.getStringExtra("screen")
        setContent {
            AniTecTheme {
                WithGreenStatusBar {
                    if (review == "otp") {
                        VerifyEmailScreen(RegistrationUiState(email = "qa@example.invalid"),
                            onVerify = {}, onChangeEmailClick = {}, onResend = {}, onLogin = { finish() })
                    } else {
                        var problem by remember { mutableStateOf<AuthProblem?>(null) }
                        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                            Box(Modifier.weight(1f)) {
                                StartupConnectionScreen(problem) { problem = null }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                TextButton({ problem = AuthProblem.NETWORK }) { Text("Sin conexión") }
                                TextButton({ problem = AuthProblem.SERVER }) { Text("Servidor") }
                                TextButton({ finish() }) { Text("Cerrar QA") }
                            }
                        }
                    }
                }
            }
        }
    }
}
