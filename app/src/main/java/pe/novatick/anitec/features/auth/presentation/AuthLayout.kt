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
import pe.novatick.anitec.ui.theme.NeutralDark
import pe.novatick.anitec.ui.theme.NeutralSlate
import pe.novatick.anitec.ui.theme.Poppins
import pe.novatick.anitec.ui.theme.PrimaryGreen
import pe.novatick.anitec.ui.theme.PrimaryGreenAccent

@Composable
internal fun AuthViewport(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.White)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
        .navigationBarsPadding().imePadding(),
        contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().fillMaxHeight()
            .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

@Composable
internal fun AuthIllustratedHeader(
    title: String, illustration: Int, description: String, curve: Shape, login: Boolean = false,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().clip(curve).background(PrimaryGreenAccent)) {
        val minimum = if (login) (maxWidth * .79f).coerceIn(204.dp, 340.dp)
            else (maxWidth * .61f).coerceIn(174.dp, 264.dp)
        Box(Modifier.fillMaxWidth().heightIn(min = minimum).statusBarsPadding()) {
            Image(painterResource(illustration), description,
                Modifier.align(Alignment.CenterEnd).fillMaxWidth(if (login) .55f else .44f)
                    .heightIn(max = minimum), contentScale = ContentScale.Fit, alignment = Alignment.CenterEnd)
            Text(title, Modifier.align(Alignment.CenterStart).fillMaxWidth(if (login) .61f else .68f)
                .padding(start = 24.dp, top = 28.dp, bottom = 40.dp),
                fontFamily = Poppins, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp,
                lineHeight = 40.sp, color = Color.White)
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
