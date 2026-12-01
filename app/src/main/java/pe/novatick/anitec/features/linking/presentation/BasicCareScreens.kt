package pe.novatick.anitec.features.linking.presentation
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import pe.novatick.anitec.R
import pe.novatick.anitec.features.auth.domain.AuthProblem
import pe.novatick.anitec.features.linking.domain.HomeVisit
import pe.novatick.anitec.features.livestock.domain.*
import pe.novatick.anitec.features.livestock.presentation.*
import pe.novatick.anitec.ui.theme.*

@Composable internal fun LatestCareSection(animal:AnimalDetail,open:(String)->Unit,openHistory:()->Unit){
 Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
  LsText(stringResource(R.string.care_history), Modifier.weight(1f), bold = true)
  if (!animal.recentCare.isNullOrEmpty()) {
   TextButton(openHistory, Modifier.testTag("care_view_all")) {
    val total = animal.attentionsCount
    val label = if (total != null) stringResource(R.string.care_view_all_count, total)
        else stringResource(R.string.care_view_all)
    LsText(label, size = 12, bold = true, color = PrimaryGreen)
   }
  }
 }
 val items = animal.recentCare
 when {
  items == null -> LsNotice(stringResource(R.string.care_unavailable))
  items.isEmpty() -> LsNotice(stringResource(R.string.care_empty))
  else -> HistoryCard(items.first(), tag = "care_latest") { open(items.first().id) }
 }
}
@Composable
fun BasicCareForm(
 vm: BasicCareViewModel,
 farmer: String = "",
 animal: String = "",
 animalContext: AnimalDetail? = null,
 back: () -> Unit,
 reconcile: ((String, String) -> Unit)? = null,
 visit: HomeVisit? = null,
 editing: BasicCare? = null,
 confirmed: ((BasicCare) -> Unit)? = null,
 saved: (String, String) -> Unit,
) {
 val s by vm.state.collectAsState()
 val choices by vm.selection.collectAsState()
 val selectTarget = farmer.isEmpty() && animal.isEmpty()
 LaunchedEffect(farmer, animal, visit?.id, editing?.id) {
  vm.begin(farmer, animal, visit, editing)
  if (editing != null) vm.readCareItems(animal, editing.id)
 }
 LaunchedEffect(s.saved) {
  s.saved?.let { result ->
   vm.consumeSaved()
   if (confirmed != null) confirmed(result) else saved(s.farmerId, result.animalId)
  }
 }
 val duplicate = s.error?.code == "ATTENTION_ALREADY_EXISTS"
 val conflict = s.error?.code == "ATTENTION_VERSION_CONFLICT"
 val locked = s.busy || s.uncertain || duplicate || conflict
 val maxDate = vm.maxDate()
 val errors = if (s.attempted) careFormErrors(s, maxDate) else emptyMap()
 val firstInvalid = errors.keys.firstOrNull()
 val invalidFieldRequester = remember { BringIntoViewRequester() }
 val scrollToField: (String) -> Modifier = { field ->
  if (field == firstInvalid) Modifier.bringIntoViewRequester(invalidFieldRequester) else Modifier
 }
 LaunchedEffect(s.validationAttempt) {
  if (s.validationAttempt > 0 && firstInvalid != null) invalidFieldRequester.bringIntoView()
 }
 var picker by remember { mutableStateOf(false) }
 if (picker) {
  CivilDatePicker(s.date, vm.today(), { picker = false }, maxDate) {
   vm.date(it)
   picker = false
  }
 }
 AnimalPage(stringResource(if (editing == null) R.string.lk_record_care else R.string.cl_edit_attention), back, busy = s.busy,
  subtitle = stringResource(if (editing == null) R.string.care_form_sub else R.string.cl_edit_sub), pinnedHeader = true,
 ) {
  if (selectTarget) {
   val farmers = choices.farmers.value.orEmpty()
   val owner = farmers.firstOrNull { it.id == s.farmerId }
   AnimalSelect(
    stringResource(R.string.care_farmer), owner?.name ?: stringResource(R.string.care_select_farmer),
    farmers.map { it.id to it.name }, !locked && farmers.isNotEmpty(), "care_farmer",
    valueColor = if (owner == null) NeutralSlate else LivestockVisuals.Ink,
    onSelect = vm::chooseFarmer,
   )
   if (choices.farmers.loading) LsLoading(stringResource(R.string.lk_loading))
   if (choices.farmers.value?.isEmpty() == true) LsNotice(stringResource(R.string.care_no_farmers))
   choices.farmers.error?.let {
    LsNotice(animalFailureText(it), true)
    LsAction(stringResource(R.string.lk_reload), vm::loadFarmers, enabled = !locked)
   }
   val inventory = choices.inventory.value
   val animals = inventory?.content.orEmpty().map { candidate ->
    val name = candidate.name?.takeIf(String::isNotBlank)
    val nameAndCode = if (name == null) candidate.code else stringResource(R.string.care_byline, name, candidate.code)
    val farm = inventory?.farmNames?.get(candidate.farmId)
    candidate.id to if (farm == null) nameAndCode else stringResource(R.string.care_byline, nameAndCode, farm)
   }
   val chosen = animals.firstOrNull { it.first == s.animalId }
   Column(scrollToField("animalId"), verticalArrangement = Arrangement.spacedBy(5.dp)) {
    AnimalSelect(
     stringResource(R.string.care_animal), chosen?.second ?: stringResource(R.string.care_select_animal),
     animals, !locked && owner != null && animals.isNotEmpty(), "care_animal",
     valueColor = if (chosen == null) NeutralSlate else LivestockVisuals.Ink,
     onSelect = vm::chooseAnimal,
    )
    if (errors.containsKey("animalId")) CareFieldError(stringResource(R.string.care_target_required))
   }
   if (choices.inventory.loading) LsLoading(stringResource(R.string.lk_loading))
   if (inventory?.content?.isEmpty() == true) LsNotice(stringResource(R.string.lk_no_animals))
   choices.inventory.error?.let {
    LsNotice(animalFailureText(it), true)
    LsAction(stringResource(R.string.lk_reload), { vm.chooseFarmer(s.farmerId) }, enabled = !locked)
   }
  } else {
   visit?.let { LsNotice(it.farmer) }
   animalContext?.let { info ->
    val name = info.name?.takeIf(String::isNotBlank)
    val nameAndCode = if (name == null) info.code else stringResource(R.string.care_byline, name, info.code)
    LsNotice(stringResource(R.string.care_byline, nameAndCode, info.farmName))
   }
  }
  ClinicalDateField(
   s.date, maxDate, stringResource(R.string.care_date), "care_date", !locked,
   errors["attentionDate"]?.let { stringResource(it) }, scrollToField("attentionDate"),
  ) { picker = true }
  Column(scrollToField("title")) {
   ClinicalTextField(
    s.title, vm::title, stringResource(R.string.care_reason), stringResource(R.string.care_reason_hint),
    "care_title", ClinicalTextLimits.SHORT, !locked, errors["title"]?.let { stringResource(it) },
   )
  }
  Column(scrollToField("description")) {
   ClinicalTextField(
    s.description, vm::description, stringResource(R.string.care_description),
    stringResource(R.string.care_description_hint), "care_description",
    ClinicalTextLimits.ATTENTION_DESCRIPTION, !locked, errors["description"]?.let { stringResource(it) },
    multiline = true, interfaceLimit = true,
   )
  }
  if (editing == null) {
   ClinicalDraftFields(vm, s.draft, s.date, maxDate, locked, errors, scrollToField)
  } else {
   ExistingClinicalComponents(vm, editing)
  }
  s.error?.let { error ->
   if (error.status != 400 || errors.isEmpty()) {
    val message = when {
     error.problem == AuthProblem.RELOGIN || error.problem == AuthProblem.UNAUTHORIZED -> stringResource(R.string.lk_session)
     error.problem == AuthProblem.NETWORK -> stringResource(R.string.care_save_network)
     duplicate -> stringResource(R.string.cl_visit_duplicate)
     conflict -> stringResource(R.string.cl_edit_conflict)
     error.code == "INVALID_DATE" -> stringResource(R.string.care_server_date)
     error.status == 400 -> stringResource(R.string.care_server_validation)
     s.uncertain -> null
     else -> animalFailureText(error)
    }
    message?.let { LsNotice(it, true) }
   }
  }
  if (s.uncertain) {
   LsNotice(stringResource(R.string.care_uncertain), true)
   if (reconcile != null && s.farmerId.isNotEmpty() && s.animalId.isNotEmpty()) {
    LsAction(stringResource(R.string.cl_reconcile), { reconcile(s.farmerId, s.animalId) })
   }
  }
  if (conflict && editing != null) {
   LsAction(stringResource(R.string.cl_edit_reload), back)
  }
  if (s.busy) LsLoading(stringResource(R.string.lk_loading))
  LsAction(stringResource(if (editing == null) R.string.care_save else R.string.cl_save), vm::save, Modifier.fillMaxWidth().testTag("care_save"),
   primary = true, enabled = !locked && s.saved == null,
  )
 }
}

internal fun careFormErrors(state: BasicCareState, maxDate: String): Map<String, Int> = buildMap {
 val rejected = state.error?.takeIf { it.status == 400 }?.fields.orEmpty().map { it.first }
 if (!careAnimalIdValid(state.animalId) || "animalId" in rejected) put("animalId", R.string.care_target_required)
 when (careDateIssue(state.date, maxDate)) {
  CareDateIssue.REQUIRED -> put("attentionDate", R.string.care_date_required)
  CareDateIssue.INVALID -> put("attentionDate", R.string.care_date_invalid)
  CareDateIssue.FUTURE -> put("attentionDate", R.string.care_date_future)
  null -> if ("attentionDate" in rejected) put("attentionDate", R.string.care_date_invalid)
 }
 when (careTitleIssue(state.title)) {
  CareTitleIssue.REQUIRED -> put("title", R.string.care_title_required)
  CareTitleIssue.TOO_LONG -> put("title", R.string.care_title_limit)
  null -> if ("title" in rejected) put("title", R.string.care_title_rejected)
 }
 when {
  state.description.isBlank() || "description" in rejected -> put("description", R.string.care_description_required)
  state.description.length > ClinicalTextLimits.ATTENTION_DESCRIPTION -> put("description", R.string.cl_text_adjust)
 }
 state.draft.treatments.forEachIndexed { index, item ->
  val key = "treatments[" + index + "]"
  when {
   !componentDateValid(item.date, maxDate) || "$key.appliedDate" in rejected -> put(key, R.string.cl_treatment_date_error)
   !item.isValid(maxDate) || rejected.any { it.startsWith("$key.") } -> put(key, R.string.cl_component_rejected)
  }
 }
 state.draft.vaccinations.forEachIndexed { index, item ->
  val key = "vaccinations[" + index + "]"
  when {
   !componentDateValid(item.date, maxDate) || "$key.appliedDate" in rejected -> put(key, R.string.cl_vaccine_date_error)
   !item.isValid(maxDate) || rejected.any { it.startsWith("$key.") } -> put(key, R.string.cl_component_rejected)
  }
 }
 state.draft.careItems.forEachIndexed { index, item ->
  val key = "careItems[" + index + "]"
  if (!careItemValid(item) || "$key.content" in rejected) put(key, R.string.cl_care_content_error)
 }
}

@Composable
internal fun ClinicalDateField(
 date: String, maxDate: String, label: String, tag: String, enabled: Boolean, issue: String?,
 modifier: Modifier = Modifier, onClick: () -> Unit,
) {
 val locale = LocalConfiguration.current.locales[0]
 Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
  LsText(label, size = 12)
  Surface(
   onClick = onClick, enabled = enabled, shape = RoundedCornerShape(13.dp), color = LivestockVisuals.Pale,
   border = issue?.let { BorderStroke(1.dp, MaterialTheme.colorScheme.error) },
   modifier = Modifier.fillMaxWidth().testTag(tag).semantics {
    contentDescription = label
    if (issue != null) error(issue)
   },
  ) {
   Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically) {
    LsText(
     if (validCareDate(date)) careDateLabel(date, locale) else stringResource(R.string.cl_date_hint),
     Modifier.weight(1f), size = 12, color = if (validCareDate(date)) LivestockVisuals.Ink else LivestockVisuals.Secondary,
    )
    Icon(painterResource(R.drawable.link_calendar_official), null, Modifier.size(20.dp), tint = NeutralSlate)
   }
  }
  LsText(
   stringResource(R.string.care_date_help, careDateLabel(maxDate, locale)),
   size = 11, color = LivestockVisuals.Secondary,
  )
  issue?.let { CareFieldError(it) }
 }
}

@Composable
internal fun CareFieldError(message: String) {
 LsText(message, size = 11, color = MaterialTheme.colorScheme.error)
}

@Composable fun BasicCareDetail(
 vm: BasicCareViewModel, animal: String, id: String, animalInfo: AnimalDetail? = null,
 openCareItems: ((String) -> Unit)? = null, edit: (() -> Unit)? = null, back: () -> Unit,
) {
 val s by vm.state.collectAsState();LaunchedEffect(animal,id){vm.read(id,animal)}
 AnimalPage(stringResource(R.string.care_detail),back){
  val matches = s.readTarget == (animal to id)
  if(!matches || s.reading)LsLoading(stringResource(R.string.lk_loading))
  s.readError?.takeIf { matches }?.let{LsNotice(animalFailureText(it),true);LsAction(stringResource(R.string.lk_reload),{vm.read(id,animal)})}
  s.detail?.takeIf { matches }?.let{value->
   animalInfo?.takeIf { it.id == value.animalId }?.let { ClinicalAnimalCard(it) }
   Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),color=Color.White,border=BorderStroke(1.dp,LivestockVisuals.Border)){
    Column {
     CareDetailField(stringResource(R.string.care_related), value.title)
     HorizontalDivider(color = LivestockVisuals.Border)
     CareDetailField(stringResource(R.string.care_vet), value.vetName)
     HorizontalDivider(color = LivestockVisuals.Border)
     CareDetailField(stringResource(R.string.care_date_read), careDateLabel(value.date, LocalConfiguration.current.locales[0]))
    }
   }
   LsText(stringResource(R.string.care_summary),bold=true)
   CarePanel(value.description)
   LsText(stringResource(R.string.care_treatments), bold = true)
   if (value.treatments.isEmpty()) CarePanel(stringResource(R.string.care_no_treatments))
   value.treatments.forEach { treatment ->
    CareDatedEntry(
     treatment.name ?: treatment.description, treatment.date, Color(0xFFB45309), R.drawable.ic_book,
     treatment.description.takeIf { treatment.name != null },
    )
   }
   LsText(stringResource(R.string.care_vaccinations), bold = true)
   if (value.vaccinations.isEmpty()) CarePanel(stringResource(R.string.care_no_vaccinations))
   value.vaccinations.forEach {
    CareDatedEntry(it.name, it.date, Color(0xFF3366DD), R.drawable.ic_vaccine, it.observations)
   }
   LsText(stringResource(R.string.care_instructions), bold = true)
   val instructions = value.instructions
   if (value.version != null && openCareItems != null) {
    val accent = Color(0xFFB27300)
    Surface(
     onClick = { openCareItems(value.id) }, modifier = Modifier.fillMaxWidth().testTag("cl_open_items"),
     shape = RoundedCornerShape(14.dp), color = Color.White, border = BorderStroke(1.dp, accent),
    ) {
     Row(
      Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
     ) {
      Icon(painterResource(R.drawable.ls_document_official), null, Modifier.size(22.dp), tint = accent)
      LsText(stringResource(R.string.cl_view_items), Modifier.weight(1f), size = 12, bold = true, color = accent)
      Icon(painterResource(R.drawable.visit_chevron_official), null, Modifier.size(17.dp), tint = Color.Unspecified)
     }
    }
   } else if (instructions == null) CarePanel(stringResource(R.string.care_no_instructions))
   else {
    val accent = Color(0xFFB27300)
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = Color.White, border = BorderStroke(1.dp, accent)) {
     Row(Modifier.padding(13.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Icon(painterResource(R.drawable.ls_document_official), null, Modifier.size(22.dp), tint = accent)
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
       LsText(instructions.content, size = 12)
       instructions.authorName?.let { LsText(it, size = 10, color = NeutralSlate) }
      }
     }
    }
   }
   if (edit != null && vm.canEditAttention(value)) {
    LsAction(stringResource(R.string.cl_edit), edit, Modifier.fillMaxWidth().testTag("care_edit"),
     primary = true, icon = R.drawable.ic_edit)
   }
  }
 }
}

@Composable
private fun ExistingClinicalComponents(vm: BasicCareViewModel, detail: BasicCare) {
 val state by vm.careItems.collectAsState()
 LsText(stringResource(R.string.cl_edit_existing), bold = true)
 LsText(stringResource(R.string.care_treatments), bold = true)
 detail.treatments.forEach { treatment ->
  CareDatedEntry(treatment.name ?: treatment.description, treatment.date, Color(0xFFB45309),
   R.drawable.ic_book, treatment.description.takeIf { treatment.name != null })
 }
 if (detail.treatments.isEmpty()) CarePanel(stringResource(R.string.care_no_treatments))
 LsText(stringResource(R.string.care_vaccinations), bold = true)
 detail.vaccinations.forEach { CareDatedEntry(it.name, it.date, Color(0xFF3366DD), R.drawable.ic_vaccine, it.observations) }
 if (detail.vaccinations.isEmpty()) CarePanel(stringResource(R.string.care_no_vaccinations))
 LsText(stringResource(R.string.care_instructions), bold = true)
 val result = state.result.takeIf { state.target == (detail.animalId to detail.id) }
 val error = result?.error
 when {
  result == null || result.loading -> LsLoading(stringResource(R.string.lk_loading))
  error != null -> {
   LsNotice(animalFailureText(error), true)
   LsAction(stringResource(R.string.lk_reload), { vm.readCareItems(detail.animalId, detail.id) })
  }
  result.value.isNullOrEmpty() -> CarePanel(stringResource(R.string.care_no_instructions))
  else -> result.value.forEach { CarePanel(it.content) }
 }
}

@Composable
internal fun MedicalHistoryScreen(
 vm: BasicCareViewModel, animalId: String, animal: AnimalDetail?, back: () -> Unit, open: (String) -> Unit,
) {
 val history by vm.history.collectAsState()
 LaunchedEffect(animalId) { if (vm.history.value.animalId != animalId) vm.readHistory(animalId) }
 val result = if (history.animalId == animalId) history.result else LinkRead(loading = true)
 AnimalPage(stringResource(R.string.care_history), back, titleSize = 19, pinnedHeader = true, scrollContent = false) {
  animal?.takeIf { it.id == animalId }?.let { info ->
   LsText(stringResource(R.string.care_animal_context, info.name?.takeIf(String::isNotBlank) ?: info.species, info.code), bold = true)
  }
  val error = result.error
  val rows = result.value
  when {
   result.loading -> LsLoading(stringResource(R.string.lk_loading))
   error != null -> {
    LsNotice(animalFailureText(error), true)
    LsAction(stringResource(R.string.lk_reload), { vm.readHistory(animalId) })
   }
   rows.isNullOrEmpty() -> LsNotice(stringResource(R.string.care_empty))
   else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    items(rows, key = { it.id }) { row -> HistoryCard(row) { open(row.id) } }
   }
  }
 }
}

@Composable
internal fun HistoryCard(row: CareSummary, tag: String = "care_history_" + row.id, animalName: String? = null, onClick: () -> Unit) {
 Surface(
  onClick = onClick, modifier = Modifier.fillMaxWidth().testTag(tag),
  shape = RoundedCornerShape(15.dp), color = Color.White, border = BorderStroke(1.dp, LivestockVisuals.Border),
 ) {
  Row(
   Modifier.height(IntrinsicSize.Min).padding(horizontal = 13.dp, vertical = 12.dp),
   verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
   if (animalName != null) {
    Box(Modifier.size(34.dp).background(Color(0xFFFFF3DC), RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
     Icon(painterResource(R.drawable.ls_document_official), null, Modifier.size(18.dp), tint = Color(0xFFB27300))
    }
   } else {
    Box(Modifier.width(4.dp).fillMaxHeight().background(PrimaryGreenAccent, RoundedCornerShape(4.dp)))
   }
   Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
    animalName?.takeIf(String::isNotBlank)?.let { LsText(it, size = 11, bold = true, color = PrimaryGreen) }
    LsText(row.title, size = 12, bold = true)
    val date = careDateLabel(row.date, LocalConfiguration.current.locales[0])
    LsText(stringResource(R.string.care_byline, date, row.vetName), size = 10, color = NeutralSlate)
    Text(row.summary, fontFamily = Poppins, fontSize = 10.sp, lineHeight = 15.sp,
     color = LivestockVisuals.Secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
   }
   Icon(painterResource(R.drawable.visit_chevron_official), null, Modifier.size(17.dp), tint = Color.Unspecified)
  }
 }
}

@Composable
private fun CareDetailField(label: String, value: String) {
 Column(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 8.dp)) {
  LsText(label, size = 10, color = NeutralSlate)
  LsText(value, size = 12, bold = true)
 }
}

@Composable
private fun CarePanel(value: String) {
 Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp), color = Color(0xFFEEF3F7)) {
  LsText(value, Modifier.padding(13.dp), size = 12, color = LivestockVisuals.Secondary)
 }
}

@Composable
private fun CareDatedEntry(title: String, date: String, accent: Color, icon: Int? = null, description: String? = null) {
 Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = Color.White, border = BorderStroke(1.dp, accent)) {
  Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
   icon?.let {
    Box(Modifier.size(32.dp).background(accent.copy(alpha = 0.12f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
     Icon(painterResource(it), null, Modifier.size(20.dp), tint = accent)
    }
   }
   Column {
    LsText(title, size = 12, bold = true, color = accent)
    LsText(careDateLabel(date, LocalConfiguration.current.locales[0]), size = 10, color = NeutralSlate)
    description?.let { LsText(it, size = 12) }
   }
  }
 }
}
