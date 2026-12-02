package pe.novatick.anitec.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import pe.novatick.anitec.R
import pe.novatick.anitec.features.auth.presentation.*
import pe.novatick.anitec.features.linking.presentation.ClinicalTextField
import pe.novatick.anitec.features.linking.presentation.VisitOverlay
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import pe.novatick.anitec.ui.theme.AniTecTheme

class AuthAdaptiveUiTest {
    @get:Rule val compose = createComposeRule()
    private val resources get() = InstrumentationRegistry.getInstrumentation().targetContext.resources

    private data class Viewport(val width: Int, val height: Int, val font: Float)
    private val sizes = listOf(
        Viewport(320, 580, 1.45f), Viewport(360, 690, 1f),
        Viewport(448, 760, 1.25f), Viewport(600, 400, 1.45f),
    )

    @Composable
    private fun PreviewViewport(spec: Viewport, content: @Composable () -> Unit) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = Density(with(LocalDensity.current) { maxWidth.toPx() } / spec.width, spec.font)
            CompositionLocalProvider(LocalDensity provides density) {
                Box(Modifier.fillMaxWidth().heightIn(max = spec.height.dp)
                    .testTag("adaptive_viewport")) { content() }
            }
        }
    }

    @Test fun paintedOtpDigitsAreCenteredInAllSixCellsAtDifferentDensities() {
        var spec by mutableStateOf(sizes.first())
        compose.setContent {
            PreviewViewport(spec) {
                AniTecTheme { OtpInputField("012345") {} }
            }
        }
        for (size in sizes) {
            compose.runOnIdle { spec = size }
            repeat(6) { index ->
                val cell = compose.onNodeWithTag("otp_cell_$index", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                val digit = compose.onNodeWithTag("otp_digit_$index", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                assertEquals(cell.center.x, digit.center.x, 1.5f)
                assertEquals(cell.center.y, digit.center.y, 1.5f)
            }
        }
    }

    @Test fun welcomeActionsAndSixOtpCellsFitCompactAndWideViewports() {
        var spec by mutableStateOf(sizes.first())
        var verification by mutableStateOf(false)
        compose.setContent {
            PreviewViewport(spec) {
                AniTecTheme {
                    if (verification) VerifyEmailScreen(
                        RegistrationUiState(email = "qa@example.invalid", notice = RegistrationNotice.PENDING),
                        onVerify = {}, onChangeEmailClick = { verification = false }, onResend = {},
                        onLogin = { verification = false },
                    ) else WelcomeScreen({ verification = true }, { verification = true })
                }
            }
        }
        for (size in sizes) {
            compose.runOnIdle { spec = size; verification = false }
            val welcome = compose.onNodeWithText(resources.getString(R.string.welcome_sign_in))
            val signup = compose.onNodeWithText(resources.getString(R.string.welcome_register))
            signup.performScrollTo().assertIsDisplayed()
            welcome.performScrollTo().performClick()
            val root = compose.onNodeWithTag("adaptive_viewport").fetchSemanticsNode().boundsInRoot
            var right = root.left
            var cellWidth = 0f
            repeat(6) { index ->
                val box = compose.onNodeWithTag("otp_cell_$index", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                assertTrue("OTP cell outside viewport at ${size.width}dp", box.left >= right && box.right <= root.right)
                if (index == 0) cellWidth = box.width
                else assertEquals(cellWidth, box.width, 2f)
                right = box.right
            }
            val otp = compose.onNodeWithTag("verification_otp").fetchSemanticsNode().boundsInRoot
            assertEquals(root.center.x, otp.center.x, 2f)
            assertTrue(otp.width <= root.width * minOf(1f, 360f / size.width) + 2f)
            compose.onNodeWithText(resources.getString(R.string.reg_pending)).assertDoesNotExist()
            compose.onNodeWithText(resources.getString(R.string.reg_login)).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(resources.getString(R.string.reg_change)).performScrollTo().assertIsDisplayed()
        }
    }

    @Test fun sharedAuthFieldExposesFullTextMetricsAndPasswordToggleWithLargeFont() {
        var text by mutableStateOf("")
        var visible by mutableStateOf(false)
        compose.setContent {
            PreviewViewport(sizes.first()) {
                AniTecTheme {
                    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(18.dp)) {
                        AuthTextField(text, { text = it }, "Synthetic QA", true,
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
                            passwordVisible = visible, onTogglePassword = { visible = !visible },
                            modifier = Modifier.testTag("adaptive_auth_field"))
                    }
                }
            }
        }
        val field = compose.onNodeWithTag("adaptive_auth_field")
        field.performClick()
        field.performTextInput("gpyq 123")
        compose.onNodeWithContentDescription(resources.getString(R.string.auth_toggle_password)).performClick()
        field.assertTextContains("gpyq 123")
        val layouts = mutableListOf<TextLayoutResult>()
        field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val line = layouts.single()
        assertTrue(line.getLineBottom(0) <= field.fetchSemanticsNode().boundsInRoot.height)
        assertTrue(line.getLineBottom(0) > line.getLineBaseline(0))
    }

    @Test fun compactClinicalModalKeepsFieldAndActionsUsable() {
        var draft by mutableStateOf("")
        var saved by mutableStateOf(false)
        compose.setContent {
            PreviewViewport(sizes.first()) {
                AniTecTheme {
                    VisitOverlay("Indicaciones QA", {}, actions = {
                        TextButton({}) { Text("Cancelar QA") }
                        TextButton({ saved = true }) { Text("Guardar QA") }
                    }) {
                        ClinicalTextField(draft, { draft = it }, "Descripción", "Escribe aquí", "adaptive_clinical",
                            max = 400, enabled = true, issue = null, multiline = true)
                    }
                }
            }
        }
        val field = compose.onNodeWithTag("adaptive_clinical").performScrollTo()
        field.performClick()
        field.performTextInput("gpyq con acción")
        field.assertTextContains("gpyq con acción")
        compose.onNodeWithText("Cancelar QA").assertIsDisplayed()
        compose.onNodeWithText("Guardar QA").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(saved) }
    }
}
