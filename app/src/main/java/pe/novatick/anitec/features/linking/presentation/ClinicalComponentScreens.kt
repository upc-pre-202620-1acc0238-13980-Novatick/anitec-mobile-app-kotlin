package pe.novatick.anitec.features.linking.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.novatick.anitec.R
import pe.novatick.anitec.features.livestock.domain.*
import pe.novatick.anitec.features.livestock.presentation.*
import pe.novatick.anitec.ui.theme.*

private val treatmentColor = Color(0xFFB45309)
private val vaccineColor = Color(0xFF3366DD)

private enum class ClinicalEntry(
 val title: Int, val action: Int, val icon: Int, val accent: Color, val tag: String,
) {
 TREATMENT(R.string.cl_treatment_title, R.string.cl_add_treatment, R.drawable.ic_book, treatmentColor, "treatment"),
 VACCINE(R.string.cl_vaccine_title, R.string.cl_add_vaccine, R.drawable.ic_vaccine, vaccineColor, "vaccine"),
 CARE(R.string.cl_care_title, R.string.cl_add_care, R.drawable.ls_document_official, PrimaryGreen, "instruction"),
}

private data class ClinicEditor(val kind: ClinicalEntry, val index: Int? = null)

@Composable
internal fun ClinicalDraftFields(
 vm: BasicCareViewModel, draft: ClinicalDraft, attentionDate: String, maxDate: String, locked: Boolean,
 errors: Map<String, Int>, scrollToField: (String) -> Modifier,
) {
 var editor by remember { mutableStateOf<ClinicEditor?>(null) }
 if (!vm.clinicalWritesEnabled) {
  LsNotice(stringResource(R.string.cl_staging_unavailable))
  return
 }
 val locale = LocalConfiguration.current.locales[0]
 ClinicalAction(ClinicalEntry.TREATMENT, !locked) { editor = ClinicEditor(ClinicalEntry.TREATMENT) }
 draft.treatments.forEachIndexed { index, value ->
  val field = "treatments[" + index + "]"
  val issue = errors[field] ?: R.string.cl_treatment_date_error.takeUnless { componentDateValid(value.date, maxDate) }
  DraftRow(value.name.orEmpty(), value.date.takeIf(::validCareDate)?.let { careDateLabel(it, locale) },
   value.description, !locked, "treatment_" + index,
   { editor = ClinicEditor(ClinicalEntry.TREATMENT, index) }, { vm.removeTreatment(index) },
   scrollToField(field), issue?.let { stringResource(it) },
  )
 }
 ClinicalAction(ClinicalEntry.VACCINE, !locked) { editor = ClinicEditor(ClinicalEntry.VACCINE) }
 draft.vaccinations.forEachIndexed { index, value ->
  val field = "vaccinations[" + index + "]"
  val issue = errors[field] ?: R.string.cl_vaccine_date_error.takeUnless { componentDateValid(value.date, maxDate) }
  DraftRow(value.name, value.date.takeIf(::validCareDate)?.let { careDateLabel(it, locale) },
   value.observations, !locked, "vaccine_" + index,
   { editor = ClinicEditor(ClinicalEntry.VACCINE, index) }, { vm.removeVaccination(index) },
   scrollToField(field), issue?.let { stringResource(it) },
  )
 }
 LsText(stringResource(R.string.cl_draft_heading), size = 13, bold = true)
 draft.careItems.forEachIndexed { index, item ->
  val field = "careItems[" + index + "]"
  DraftRow(item, null, null, !locked, "instruction_" + index,
   { editor = ClinicEditor(ClinicalEntry.CARE, index) }, { vm.removeCareItem(index) },
   scrollToField(field), errors[field]?.let { stringResource(it) },
  )
 }
 ClinicalAction(ClinicalEntry.CARE, !locked && draft.careItems.size < MAX_CARE_ITEMS) {
  editor = ClinicEditor(ClinicalEntry.CARE)
 }
 if (draft.careItems.size == MAX_CARE_ITEMS) {
  LsNotice(stringResource(R.string.cl_care_limit, MAX_CARE_ITEMS))
 }
 ClinicalNotice(stringResource(R.string.cl_form_notice), outlined = false)

 editor?.let { entry ->
  val treatment = entry.index?.takeIf { entry.kind == ClinicalEntry.TREATMENT }?.let(draft.treatments::getOrNull)
  val vaccine = entry.index?.takeIf { entry.kind == ClinicalEntry.VACCINE }?.let(draft.vaccinations::getOrNull)
  val care = entry.index?.takeIf { entry.kind == ClinicalEntry.CARE }?.let(draft.careItems::getOrNull)
  ClinicalEditor(
   entry.kind, { editor = null }, initialName = treatment?.name ?: vaccine?.name.orEmpty(),
   initialDate = treatment?.date ?: vaccine?.date ?: attentionDate.takeIf { componentDateValid(it, maxDate) }
    ?: minOf(vm.today(), maxDate),
   today = vm.today(), maxDate = maxDate,
   initialContent = treatment?.description ?: vaccine?.observations ?: care.orEmpty(),
   editing = entry.index != null,
  ) { name, date, content ->
   val applied = when (entry.kind) {
    ClinicalEntry.TREATMENT -> vm.treatment(entry.index, CareTreatment(content, date, name))
    ClinicalEntry.VACCINE -> vm.vaccination(entry.index, CareVaccination(name, date, content.ifBlank { null }))
    ClinicalEntry.CARE -> vm.draftCareItem(entry.index, content)
   }
   if (applied) editor = null
  }
 }
}

@Composable
private fun ClinicalAction(kind: ClinicalEntry, enabled: Boolean, onClick: () -> Unit) {
 OutlinedButton(
  onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cl_add_" + kind.tag), enabled = enabled,
  shape = RoundedCornerShape(13.dp), border = BorderStroke(1.dp, kind.accent.copy(alpha = if (enabled) .65f else .25f)),
 ) {
  Icon(painterResource(kind.icon), null, Modifier.size(21.dp), tint = kind.accent)
  Spacer(Modifier.width(8.dp))
  LsText(stringResource(kind.action), bold = true, color = if (enabled) kind.accent else NeutralSlate)
 }
}

@Composable
private fun DraftRow(
 title: String, date: String?, detail: String?, enabled: Boolean, tag: String, edit: () -> Unit, remove: () -> Unit,
 modifier: Modifier = Modifier, issue: String? = null,
) {
 Surface(modifier.fillMaxWidth().testTag("cl_draft_" + tag), color = LivestockVisuals.Pale, shape = RoundedCornerShape(13.dp)) {
  Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp)) {
   LsText(title, size = 12, bold = date != null)
   date?.let { LsText(it, size = 10, color = NeutralSlate) }
   detail?.let { LsText(it, size = 11) }
   issue?.let { CareFieldError(it) }
   Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
    TextButton(edit, Modifier.testTag("cl_edit_" + tag), enabled = enabled) {
     LsText(stringResource(R.string.cl_edit), size = 11, color = PrimaryGreen)
    }
    TextButton(remove, Modifier.testTag("cl_remove_" + tag), enabled = enabled) {
     LsText(stringResource(R.string.cl_remove), size = 11, color = MaterialTheme.colorScheme.error)
    }
   }
  }
 }
}

@Composable
private fun ClinicalEditor(
 kind: ClinicalEntry, dismiss: () -> Unit, initialName: String = "", initialDate: String = "",
 initialContent: String = "", editing: Boolean = false, busy: Boolean = false, error: String? = null,
 today: String = "", maxDate: String = "",
 submit: (String, String, String) -> Unit,
) {
 var name by rememberSaveable { mutableStateOf(initialName) }
 var date by rememberSaveable { mutableStateOf(initialDate) }
 var content by rememberSaveable { mutableStateOf(initialContent) }
 var attempted by rememberSaveable { mutableStateOf(false) }
 var choosingDate by rememberSaveable { mutableStateOf(false) }
 val nameIssue = if (kind == ClinicalEntry.CARE) null else careTitleIssue(name)
 val dateValid = kind == ClinicalEntry.CARE || componentDateValid(date, maxDate)
 val contentValid = when (kind) {
  ClinicalEntry.TREATMENT -> content.isNotBlank()
  ClinicalEntry.VACCINE -> content.length <= 4000
  ClinicalEntry.CARE -> careItemValid(content)
 }
 VisitOverlay(stringResource(kind.title), dismiss, locked = busy, tag = "cl_modal_" + kind.tag, actions = {
  Button(
   dismiss, Modifier.weight(1f).heightIn(min = 48.dp).testTag("cl_cancel"), enabled = !busy,
   shape = RoundedCornerShape(13.dp),
   colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFECEE), contentColor = Color(0xFFB43242)),
  ) { LsText(stringResource(R.string.lk_cancel), size = 12, bold = true, color = Color(0xFFB43242)) }
  LsAction(stringResource(if (editing) R.string.cl_save else R.string.cl_add), {
   attempted = true
   if (nameIssue == null && dateValid && contentValid) submit(name.trim(), date, content.trim())
  }, Modifier.weight(1f).testTag("cl_apply"), primary = true, enabled = !busy)
 }) {
  if (kind != ClinicalEntry.CARE) {
   val treatment = kind == ClinicalEntry.TREATMENT
   AnimalField(
    name, { name = it }, stringResource(if (treatment) R.string.cl_treatment_name else R.string.cl_vaccine_name),
    "", "cl_name", if (attempted) when (nameIssue) {
     CareTitleIssue.REQUIRED -> stringResource(R.string.cl_name_required)
     CareTitleIssue.TOO_LONG -> stringResource(R.string.cl_name_error)
     null -> null
    } else null,
    !busy, placeholder = stringResource(if (treatment) R.string.cl_treatment_hint else R.string.cl_vaccine_hint),
   )
   val dateLabel = stringResource(if (treatment) R.string.cl_treatment_date else R.string.cl_vaccine_date)
   val dateError = if (attempted && !dateValid) {
    stringResource(if (treatment) R.string.cl_treatment_date_error else R.string.cl_vaccine_date_error)
   } else null
   ClinicalDateField(date, maxDate, dateLabel, "cl_date", !busy, dateError) { choosingDate = true }
  }
  val label = stringResource(when (kind) {
   ClinicalEntry.TREATMENT -> R.string.cl_treatment_detail
   ClinicalEntry.VACCINE -> R.string.cl_vaccine_notes
   ClinicalEntry.CARE -> R.string.cl_care_content
  })
  val placeholder = stringResource(when (kind) {
   ClinicalEntry.TREATMENT -> R.string.cl_treatment_detail_hint
   ClinicalEntry.VACCINE -> R.string.cl_vaccine_notes_hint
   ClinicalEntry.CARE -> R.string.cl_care_hint
  })
  LsText(label, size = 12)
  BasicTextField(
   content, { content = it }, enabled = !busy, minLines = 3, maxLines = 5,
   textStyle = TextStyle(fontFamily = Poppins, fontSize = 12.sp, color = LivestockVisuals.Ink),
   cursorBrush = SolidColor(kind.accent),
   modifier = Modifier.fillMaxWidth().heightIn(min = 86.dp).background(LivestockVisuals.Pale, RoundedCornerShape(13.dp))
    .padding(13.dp).testTag("cl_content").semantics { contentDescription = label },
   decorationBox = { field ->
    Box { if (content.isEmpty()) LsText(placeholder, size = 12, color = NeutralSlate); field() }
   },
  )
  if (attempted && !contentValid) {
   val message = when (kind) {
    ClinicalEntry.TREATMENT -> R.string.cl_treatment_detail_error
    ClinicalEntry.VACCINE -> R.string.cl_vaccine_notes_error
    ClinicalEntry.CARE -> R.string.cl_care_content_error
   }
   LsText(stringResource(message), size = 11, color = MaterialTheme.colorScheme.error)
  }
  error?.let { LsNotice(it, true) }
  if (busy) LsLoading(stringResource(R.string.lk_loading))
 }
 if (choosingDate) {
  CivilDatePicker(date, today, { choosingDate = false }, maxDate) {
   date = it
   choosingDate = false
  }
 }
}

@Composable
internal fun ClinicalAnimalCard(info: AnimalDetail) {
 Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, LivestockVisuals.Border)) {
  Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
   AnimalSpeciesImage(info.species)
   Column {
    LsText(info.name?.takeIf(String::isNotBlank) ?: info.code, bold = true, color = PrimaryGreen)
    LsText(stringResource(R.string.care_byline, info.code, info.species), size = 11, color = NeutralSlate)
   }
  }
 }
}

@Composable
internal fun CareItemsScreen(vm: BasicCareViewModel, animalId: String, attentionId: String, animal: AnimalDetail?, back: () -> Unit) {
 val observed by vm.careItems.collectAsState()
 val state = observed.takeIf { it.target == (animalId to attentionId) }
 val result = state?.result
 var editing by rememberSaveable(animalId, attentionId) { mutableStateOf(false) }
 LaunchedEffect(animalId, attentionId) { vm.readCareItems(animalId, attentionId) }
 LaunchedEffect(state?.canAdd, result?.loading, state?.uncertain) {
  if (result?.loading == true || state?.uncertain == true || state?.canAdd == false) editing = false
 }
 AnimalPage(stringResource(R.string.care_instructions), back, busy = state?.adding == true, titleSize = 18, pinnedHeader = true) {
  animal?.takeIf { it.id == animalId }?.let { ClinicalAnimalCard(it) }
  LsText(stringResource(R.string.cl_care_list), bold = true)
  val error = result?.error
  when {
   result == null || result.loading -> LsLoading(stringResource(R.string.lk_loading))
   error != null -> {
    LsNotice(animalFailureText(error), true)
    LsAction(stringResource(R.string.lk_reload), { vm.readCareItems(animalId, attentionId) })
   }
   result.value.isNullOrEmpty() -> LsNotice(stringResource(R.string.care_no_instructions))
   else -> result.value.forEach { item ->
    Surface(Modifier.fillMaxWidth().testTag("cl_item_" + item.id), shape = RoundedCornerShape(13.dp), color = Color.White, shadowElevation = 3.dp) {
     Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.width(3.dp).fillMaxHeight().background(vaccineColor))
      LsText(item.content, Modifier.weight(1f).padding(horizontal = 13.dp, vertical = 10.dp), size = 12)
     }
    }
   }
  }
  if (vm.farmerReadOnly && result?.value != null) {
   ClinicalNotice(stringResource(R.string.cl_read_only), outlined = true)
  }
  if (state?.uncertain == true) {
   LsNotice(stringResource(R.string.cl_item_uncertain), true)
   if (result?.error == null && result?.loading == false) {
    LsAction(stringResource(R.string.lk_reload), { vm.readCareItems(animalId, attentionId) })
   }
  }
  if (state?.canAdd == true && !state.uncertain) {
   LsAction(stringResource(R.string.cl_plus_add), { editing = true }, Modifier.fillMaxWidth().testTag("cl_add_existing"), primary = true)
  }
 }
 if (editing && state?.canAdd == true && !state.uncertain) {
  ClinicalEditor(ClinicalEntry.CARE, { editing = false }, busy = state.adding, error = state.addError?.let { animalFailureText(it) }) {
   _, _, content -> vm.addCareItem(content)
  }
 }
}

@Composable
private fun ClinicalNotice(message: String, outlined: Boolean) {
 Surface(
  Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
  color = if (outlined) Color.White else LivestockVisuals.Mint,
  border = if (outlined) BorderStroke(1.dp, PrimaryGreen) else null,
 ) {
  Row(Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
   Icon(painterResource(R.drawable.ls_document_official), null, Modifier.size(19.dp), tint = PrimaryGreen)
   LsText(message, Modifier.weight(1f), size = 11, color = PrimaryGreen)
  }
 }
}
