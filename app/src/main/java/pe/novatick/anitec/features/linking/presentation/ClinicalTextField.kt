package pe.novatick.anitec.features.linking.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.novatick.anitec.R
import pe.novatick.anitec.features.livestock.domain.ClinicalTextLimits
import pe.novatick.anitec.features.livestock.presentation.AnimalField
import pe.novatick.anitec.features.livestock.presentation.LivestockVisuals
import pe.novatick.anitec.features.livestock.presentation.LsText
import pe.novatick.anitec.ui.theme.NeutralSlate
import pe.novatick.anitec.ui.theme.Poppins
import pe.novatick.anitec.ui.theme.PrimaryGreen

@Composable
internal fun ClinicalTextField(
 value: String, onChange: (String) -> Unit, label: String, placeholder: String, tag: String,
 max: Int, enabled: Boolean, issue: String?, multiline: Boolean = false,
 interfaceLimit: Boolean = false, accent: Color = PrimaryGreen,
) {
 var rejected by remember { mutableStateOf(false) }
 val update: (String) -> Unit = { proposed ->
  rejected = !ClinicalTextLimits.acceptsEdit(value, proposed, max)
  if (!rejected) onChange(proposed)
 }
 val feedback = when {
  rejected -> stringResource(R.string.cl_text_rejected, max)
  value.length > max -> stringResource(R.string.cl_text_over_limit, max)
  else -> issue
 }
 Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
  if (multiline) {
   LsText(label, size = 12)
   BasicTextField(
    value, update, enabled = enabled, minLines = 3, maxLines = 5,
    textStyle = TextStyle(fontFamily = Poppins, fontSize = 12.sp, lineHeight = 19.sp,
     platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = true), color = LivestockVisuals.Ink),
    cursorBrush = SolidColor(accent),
    modifier = Modifier.fillMaxWidth().heightIn(min = 86.dp)
     .background(LivestockVisuals.Pale, RoundedCornerShape(13.dp)).padding(13.dp)
     .testTag(tag).semantics {
      contentDescription = label
      feedback?.let { error(it) }
     },
    decorationBox = { editor ->
     Box {
      if (value.isEmpty()) LsText(placeholder, size = 12, color = NeutralSlate)
      editor()
     }
    },
   )
   feedback?.let { CareFieldError(it) }
  } else {
   AnimalField(value, update, label, "", tag, feedback, enabled, placeholder = placeholder)
  }
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
   if (interfaceLimit) {
    LsText(stringResource(R.string.cl_text_interface_limit), Modifier.weight(1f),
     size = 10, color = LivestockVisuals.Secondary)
   } else {
    Spacer(Modifier.weight(1f))
   }
   val color = when {
    value.length >= max -> MaterialTheme.colorScheme.error
    value.length >= max * 9 / 10 -> Color(0xFF8A5200)
    else -> LivestockVisuals.Secondary
   }
   val count = stringResource(R.string.cl_text_count, value.length, max)
   val spoken = stringResource(R.string.cl_text_count_accessible, value.length, max)
   LsText(count, Modifier.testTag(tag + "_count").semantics { contentDescription = spoken }, size = 10, color = color)
  }
 }
}
