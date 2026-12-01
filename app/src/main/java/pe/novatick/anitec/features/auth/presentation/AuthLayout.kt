package pe.novatick.anitec.features.auth.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.novatick.anitec.R
import pe.novatick.anitec.ui.components.GreenStatusBarBackground
import pe.novatick.anitec.ui.theme.NeutralDark
import pe.novatick.anitec.ui.theme.NeutralSlate
import pe.novatick.anitec.ui.theme.Poppins
import pe.novatick.anitec.ui.theme.PrimaryGreen
import pe.novatick.anitec.ui.theme.PrimaryGreenAccent

@Composable
internal fun AuthViewport(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.White)) {
        Box(Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .navigationBarsPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().fillMaxHeight()
                .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally, content = content)
        }
        GreenStatusBarBackground()
    }
}

@Composable
internal fun AuthIllustratedHeader(
    title: String, illustration: Int, description: String, curve: Shape, login: Boolean = false,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = (maxWidth / 393.dp).coerceIn(.75f, 1.1f)
        val headerHeight = (if (login) 480.dp else 250.dp) * scale
        val illustrationHeight = (if (login) 520.dp else 260.dp) * scale
        val titleBottom = (if (login) 180.dp else 62.dp) * scale
        Box(Modifier.fillMaxWidth().heightIn(min = headerHeight)) {
            Spacer(Modifier.matchParentSize().clip(curve).background(PrimaryGreenAccent))
            Box(Modifier.matchParentSize()) {
                Image(painterResource(illustration), description,
                    Modifier.align(Alignment.TopEnd)
                        .offset(x = (if (login) 15.dp else 10.dp) * scale)
                        .wrapContentHeight(Alignment.Top, unbounded = true)
                        .height(illustrationHeight)
                        .statusBarsPadding(),
                    contentScale = ContentScale.FillHeight, alignment = Alignment.TopEnd)
            }
            Text(title, Modifier.align(Alignment.BottomStart).fillMaxWidth(if (login) .71f else .68f)
                .statusBarsPadding().padding(start = 24.dp, top = 24.dp, bottom = titleBottom),
                fontFamily = Poppins, fontWeight = FontWeight.ExtraBold,
                fontSize = if (login) 38.sp else 36.sp,
                lineHeight = if (login) 44.sp else 42.sp, color = Color.White)
        }
    }
}

@Composable
internal fun AuthTextField(
    value: String, onValueChange: (String) -> Unit, placeholder: String, enabled: Boolean,
    keyboardType: KeyboardType = KeyboardType.Text, passwordVisible: Boolean = false,
    onTogglePassword: (() -> Unit)? = null, modifier: Modifier = Modifier,
) {
    val fill = Color(0xFFF3F5F8)
    val style = TextStyle(fontFamily = Poppins, fontSize = 14.sp, lineHeight = 21.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = true))
    TextField(value, onValueChange, modifier.fillMaxWidth().heightIn(min = 56.dp),
        enabled = enabled, singleLine = true, textStyle = style,
        placeholder = { Text(placeholder, style = style, color = NeutralSlate) },
        visualTransformation = if (keyboardType == KeyboardType.Password && !passwordVisible)
            PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        trailingIcon = onTogglePassword?.let { toggle -> {
            IconButton(onClick = toggle, enabled = enabled) {
                Icon(painterResource(if (passwordVisible) R.drawable.ic_eye_on else R.drawable.ic_eye_off),
                    stringResource(R.string.auth_toggle_password), Modifier.size(22.dp), tint = NeutralSlate)
            }
        } },
        shape = RoundedCornerShape(12.dp),
        colors = TextFieldDefaults.colors(focusedTextColor = NeutralDark, unfocusedTextColor = NeutralDark,
            cursorColor = PrimaryGreen, focusedContainerColor = fill, unfocusedContainerColor = fill,
            disabledContainerColor = fill, focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent))
}
