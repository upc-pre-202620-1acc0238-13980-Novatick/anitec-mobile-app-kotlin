package pe.novatick.anitec.linking
import android.content.res.Configuration
import androidx.compose.runtime.*
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.*
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.Assert.*
import pe.novatick.anitec.R
import pe.novatick.anitec.debug.*
import pe.novatick.anitec.features.auth.domain.*
import pe.novatick.anitec.features.linking.domain.*
import pe.novatick.anitec.features.linking.presentation.*
import pe.novatick.anitec.features.livestock.domain.*
import pe.novatick.anitec.features.livestock.presentation.*
import pe.novatick.anitec.ui.theme.AniTecTheme
import java.util.Locale

class BasicCareUiTest {
 @get:Rule val compose=createComposeRule()
 private class Fake(override val clinicalWritesEnabled: Boolean = false) : LinkingRepository by DebugLinkingRepository() {
  private val base=DebugLinkingRepository();var posts=0;var record:BasicCare?=null
  override suspend fun animal(farmerId:String,animalId:String)=base.animal(farmerId,animalId).copy(recentCare=record?.let{listOf(CareSummary(it.id,it.title,it.vetName,it.date,it.description))} ?: emptyList())
  var submitted: NewBasicCare? = null
  var carePosts = 0
  private val instructions = mutableListOf<CareItem>()
  override suspend fun createCare(farmerId: String, input: NewBasicCare): BasicCare {
   posts++
   submitted = input
   val result = BasicCare(
    "90000000-0000-4000-8000-000000000001", input.animalId, input.title, input.description, input.date,
    DebugLinkingRepository.VET, "QA Vet", input.draft.treatments, input.draft.vaccinations,
    version = if (clinicalWritesEnabled) 0 else null,
   )
   record = result
   input.draft.careItems.forEach { insertItem(result.id, it) }
   return result
  }
  override suspend fun careItems(attentionId: String) = instructions.filter { it.attentionId == attentionId }
  override suspend fun addCareItem(attentionId: String, animalId: String, content: String): CareItem {
   carePosts++
   return insertItem(attentionId, content)
  }
  private fun insertItem(attentionId: String, text: String) =
   CareItem((instructions.size + 1).toString(), attentionId, text, DebugLinkingRepository.VET, "QA Vet",
    "2020-02-29T12:00:00Z", CareItemSource.INDEPENDENT).also(instructions::add)
  override suspend fun medicalHistory(animalId: String) = listOfNotNull(record?.takeIf { it.animalId == animalId }?.let {
   CareSummary(it.id, it.title, it.vetName, it.date, it.description)
  })
  override suspend fun care(id:String,animalId:String)=record!!.also{assertEquals(id,it.id);assertEquals(animalId,it.animalId)}
 }
 private lateinit var context:android.content.Context
 private fun open(language:String,content:@Composable ()->Unit){val base=InstrumentationRegistry.getInstrumentation().targetContext;val config=Configuration(base.resources.configuration).apply{setLocale(Locale.forLanguageTag(language));fontScale=1f};context=base.createConfigurationContext(config)
  compose.setContent{val density=LocalDensity.current;CompositionLocalProvider(LocalContext provides context,LocalResources provides context.resources,LocalConfiguration provides config,LocalDensity provides Density(density.density,1f)){AniTecTheme{content()}}}
 }
 private fun text(id:Int)=context.getString(id)
 private fun capture(name:String){if(InstrumentationRegistry.getArguments().getString("captureBasicCare")=="true"){compose.waitForIdle();val bitmap=InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot();java.io.File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir,"care-$name.png").outputStream().use{bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}}}
 private fun vet(language:String){val repo=Fake()
  open(language){VeterinaryLinkingShell(repo,Profile(DebugLinkingRepository.VET,"qa@example.invalid","QA","Vet",Role.VETERINARIO),{})}
  compose.onNodeWithText(text(R.string.lk_farmers)).performClick();compose.onNodeWithText("Luis Martínez").performScrollTo().performClick()
  compose.onNodeWithTag("linked_view_animals").performScrollTo().performClick();compose.onNodeWithText("Luna").performScrollTo().performClick()
  compose.onNodeWithTag("vet_care_unavailable").performScrollTo().performClick()
  compose.onNodeWithTag("care_save").performScrollTo().performClick();compose.runOnIdle{assertEquals(0,repo.posts)}
  compose.onNodeWithTag("care_title").performScrollTo().performTextInput("Consulta básica")
  compose.onNodeWithTag("care_description").performScrollTo().performTextInput("Descripción clínica controlada.")
  androidx.test.espresso.Espresso.closeSoftKeyboard();capture("$language-form")
  compose.onNodeWithTag("care_save").performScrollTo().performClick()
  compose.waitUntil(8000){compose.onAllNodesWithTag("care_latest").fetchSemanticsNodes().isNotEmpty()}
  compose.runOnIdle{assertEquals(1,repo.posts)}
  compose.onNodeWithTag("care_latest").performScrollTo().performClick()
  compose.waitUntil(8000){compose.onAllNodesWithText("Descripción clínica controlada.").fetchSemanticsNodes().isNotEmpty()}
  compose.onNodeWithTag("care_save").assertDoesNotExist();compose.onNodeWithText(text(R.string.care_detail)).assertExists();capture("$language-detail")
 }
 private fun owner(language:String){val repo=Fake();val base=DebugLivestockRepository();val animal=base.animalsForTest()
  repo.record=BasicCare("90000000-0000-4000-8000-000000000001",animal,"Consulta QA","Descripción visible al propietario.","2020-02-29",DebugLinkingRepository.VET,"QA Vet")
  val livestock=object:LivestockRepository by base{override suspend fun animal(id:String)=base.animal(id).copy(recentCare=listOf(CareSummary(repo.record!!.id,repo.record!!.title,"QA Vet","2020-02-29","Summary")))}
  open(language){val vm=remember{LivestockViewModel(livestock)};DisposableEffect(vm){vm.start();onDispose{vm.close()}};LivestockShell(vm,Profile(base.owner,"qa@example.invalid","QA","Owner",Role.GANADERO),{},repo)}
  compose.onNodeWithText(text(R.string.ls_tab_cattle)).performClick()
  compose.onNodeWithText("Luna").performScrollTo().performClick()
  compose.onNodeWithTag("care_view_all").performScrollTo().performClick()
  val historyTag = "care_history_" + repo.record!!.id
  compose.waitUntil(8000){compose.onAllNodesWithTag(historyTag).fetchSemanticsNodes().isNotEmpty()}
  compose.onNodeWithTag(historyTag).performClick()
  compose.waitUntil(8000){compose.onAllNodesWithText("Descripción visible al propietario.").fetchSemanticsNodes().isNotEmpty()}
  compose.onNodeWithTag("care_save").assertDoesNotExist();compose.onNodeWithTag("vet_care_unavailable").assertDoesNotExist();compose.runOnIdle{assertEquals(0,repo.posts)}
 }
 private fun DebugLivestockRepository.animalsForTest()=java.util.UUID(0L,100L).toString()
 @Test fun spanishVetCreatesAndOpensLatest()=vet("es")
 @Test fun englishVetCreatesAndOpensLatest()=vet("en")
 @Test fun spanishOwnerReadsLatestWithoutWriteActions()=owner("es")
 @Test fun englishOwnerReadsLatestWithoutWriteActions()=owner("en")
 @Test fun profileDraftCancelsEditsAndSavesComponentsTogether() {
  val repo = Fake(clinicalWritesEnabled = true)
  lateinit var focusManager: FocusManager
  open("es") {
   val currentFocusManager = LocalFocusManager.current
   SideEffect { focusManager = currentFocusManager }
   VeterinaryLinkingShell(repo, Profile(DebugLinkingRepository.VET, "qa@example.invalid", "QA", "Vet", Role.VETERINARIO), {})
  }
  compose.onNodeWithText(text(R.string.lk_farmers)).performClick()
  compose.onNodeWithText("Luis Martínez").performScrollTo().performClick()
  compose.onNodeWithTag("linked_view_animals").performScrollTo().performClick()
  compose.onNodeWithText("Luna").performScrollTo().performClick()
  tap("vet_care_unavailable")
  compose.onNodeWithTag("care_title").performScrollTo().performTextInput("Control QA")
  compose.onNodeWithTag("care_description").performScrollTo().performTextInput("Control sintético")
  compose.runOnIdle { focusManager.clearFocus() }

  tap("cl_add_treatment")
  compose.onNodeWithText(text(R.string.cl_treatment_title)).assertIsDisplayed()
  compose.onNodeWithTag("cl_apply").performClick()
  compose.onNodeWithText(text(R.string.cl_name_required)).assertExists()
  chooseToday()
  compose.onNodeWithTag("cl_name").performTextInput("Limpieza")
  compose.onNodeWithTag("cl_content").performTextInput("Detalle original")
  compose.onNodeWithTag("cl_apply").assertIsDisplayed().performClick()
  tap("cl_edit_treatment_0")
  compose.onNodeWithTag("cl_content").performTextReplacement("Detalle revisado")
  compose.onNodeWithTag("cl_apply").performClick()

  tap("cl_add_vaccine")
  chooseToday()
  compose.onNodeWithTag("cl_name").performTextInput("Vacuna QA")
  compose.onNodeWithTag("cl_apply").performClick()
  tap("cl_add_instruction")
  compose.onNodeWithTag("cl_content").performTextInput("Texto cancelado")
  compose.onNodeWithTag("cl_cancel").assertIsDisplayed().performClick()
  compose.onNodeWithText("Texto cancelado").assertDoesNotExist()
  for (item in listOf("Observar apetito", "Mantener agua")) {
   tap("cl_add_instruction")
   compose.onNodeWithTag("cl_content").performTextInput(item)
   compose.onNodeWithTag("cl_apply").performClick()
  }
  compose.runOnIdle { assertEquals(0, repo.posts); assertEquals(0, repo.carePosts) }
  tap("care_save")
  compose.waitUntil(8000) { compose.onAllNodesWithTag("care_latest").fetchSemanticsNodes().isNotEmpty() }
  compose.runOnIdle {
   assertEquals(1, repo.posts)
   assertEquals("Detalle revisado", repo.submitted!!.draft.treatments.single().description)
   assertNull(repo.submitted!!.draft.vaccinations.single().observations)
   assertEquals(listOf("Observar apetito", "Mantener agua"), repo.submitted!!.draft.careItems)
  }
  tap("care_latest")
  tap("cl_open_items")
  compose.onNodeWithText("Observar apetito").assertExists()
  tap("cl_add_existing")
  compose.onNodeWithTag("cl_content").performTextInput("Cuidado posterior")
  compose.onNodeWithTag("cl_apply").performClick()
  compose.waitUntil(8000) { compose.onAllNodesWithText("Cuidado posterior").fetchSemanticsNodes().isNotEmpty() }
  compose.runOnIdle { assertEquals(1, repo.carePosts) }
 }

 @Test fun englishFarmerReadsCareWithoutWritingControls() {
  val repo = Fake(clinicalWritesEnabled = true)
  val base = DebugLivestockRepository()
  val animal = base.animalsForTest()
  kotlinx.coroutines.runBlocking {
   repo.createCare(base.owner, NewBasicCare(animal, "Care QA", "Description QA", "2020-02-29",
    ClinicalDraft(careItems = listOf("Keep clean water available"))))
  }
  val livestock = object : LivestockRepository by base {
   override suspend fun animal(id: String) = base.animal(id).copy(recentCare = repo.medicalHistory(id))
  }
  open("en") {
   val vm = remember { LivestockViewModel(livestock) }
   DisposableEffect(vm) { vm.start(); onDispose { vm.close() } }
   LivestockShell(vm, Profile(base.owner, "qa@example.invalid", "QA", "Owner", Role.GANADERO), {}, repo)
  }
  compose.onNodeWithText(text(R.string.ls_tab_cattle)).performClick()
  compose.onNodeWithText("Luna").performScrollTo().performClick()
  tap("care_latest")
  tap("cl_open_items")
  compose.onNodeWithText("Keep clean water available").assertExists()
  compose.onNodeWithText(text(R.string.cl_read_only)).assertExists()
  compose.onNodeWithTag("cl_add_existing").assertDoesNotExist()
 }

 private fun tap(tag: String) {
  compose.onNodeWithTag(tag).performScrollTo().performClick()
 }

 private fun chooseToday() {
  compose.onNodeWithTag("cl_date").performClick()
  val today = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
  compose.onNodeWithTag("vis_pick_" + today).performClick()
 }

 @Test fun homeFormScrollsToFirstErrorAndKeepsDraftWhileCorrectingReasonAndDate() {
  val repo = Fake(clinicalWritesEnabled = true)
  open("es") {
   VeterinaryLinkingShell(repo, Profile(DebugLinkingRepository.VET, "qa@example.invalid", "QA", "Vet", Role.VETERINARIO), {})
  }
  compose.onNodeWithText(text(R.string.lk_record_care)).performScrollTo().performClick()
  tap("care_farmer")
  compose.onNodeWithText("Luis Martínez").performClick()
  tap("care_animal")
  compose.onNodeWithText("Luna", substring = true).performClick()
  tap("care_save")
  compose.onNodeWithText(text(R.string.care_title_required)).assertIsDisplayed()
  compose.onNodeWithText(text(R.string.care_description_required)).assertExists()
  compose.runOnIdle { assertEquals(0, repo.posts) }

  compose.onNodeWithTag("care_title").performScrollTo().performTextInput("á".repeat(150))
  compose.onNodeWithTag("care_title_count").assertTextEquals("150/150")
  compose.onNodeWithTag("care_title").performTextInput("ñ")
  val rejected = context.getString(R.string.cl_text_rejected, 150)
  compose.onNodeWithText(rejected).assertExists()
  compose.onNodeWithTag("care_title_count").assertTextEquals("150/150")
  compose.onNodeWithTag("care_description").performScrollTo().performTextInput("QA datos ficticios")
  androidx.test.espresso.Espresso.closeSoftKeyboard()
  tap("cl_add_instruction")
  compose.onNodeWithTag("cl_content").performTextInput("Texto conservado")
  compose.onNodeWithTag("cl_apply").performClick()
  compose.onNodeWithTag("care_title_count").assertTextEquals("150/150")
  compose.runOnIdle { assertEquals(0, repo.posts) }

  compose.onNodeWithTag("care_title").performScrollTo().performTextReplacement("Control QA")
  compose.onNodeWithText(rejected).assertDoesNotExist()
  androidx.test.espresso.Espresso.closeSoftKeyboard()
  tap("care_date")
  val today = minOf(civilDateAt(System.currentTimeMillis()), clinicalDateLimit())
  val selectedDay = "vis_pick_" + today
  compose.onNodeWithTag(selectedDay).assertIsSelected()
  compose.onNodeWithTag("vis_month_previous").performClick()
  compose.onNodeWithTag("calendar_cancel").performClick()
  tap("care_date")
  compose.onNodeWithTag(selectedDay).assertIsSelected()
  compose.onNodeWithTag("calendar_cancel").performClick()
  compose.onNodeWithText("Texto conservado").assertExists()
  tap("care_save")
  compose.waitUntil(8000) { compose.onAllNodesWithTag("care_latest").fetchSemanticsNodes().isNotEmpty() }
  compose.runOnIdle {
   assertEquals(1, repo.posts)
   assertEquals("QA datos ficticios", repo.submitted!!.description)
   assertEquals(listOf("Texto conservado"), repo.submitted!!.draft.careItems)
  }
 }

 @Test fun calendarDistinguishesTodayFromSelectionAndNavigatesLeapYearAndCancel() {
  var committed = "2024-03-01"
  open("en") {
   var selection by remember { mutableStateOf(committed) }
   var show by remember { mutableStateOf(true) }
   if (show) {
    CivilDatePicker(selection, "2024-03-01", { show = false }, "2024-03-01") {
     committed = it
     selection = it
    }
   }
  }
  compose.onNodeWithTag("calendar_month").assertTextEquals("March 2024")
  compose.onNodeWithTag("vis_pick_2024-03-01").assertIsSelected().assertIsEnabled()
  compose.onNodeWithTag("calendar_today_dot", useUnmergedTree = true).assertIsDisplayed()
  compose.onNodeWithTag("vis_pick_2024-03-02").assertIsNotEnabled()
  compose.onNodeWithTag("vis_month_next").assertIsNotEnabled()
  compose.onNodeWithTag("vis_month_previous").performClick()
  compose.onNodeWithTag("calendar_month").assertTextEquals("February 2024")
  compose.onNodeWithTag("vis_pick_2024-02-29").assertIsEnabled().performClick().assertIsSelected()
  compose.onNodeWithTag("vis_pick_2024-02-30").assertDoesNotExist()
  compose.onNodeWithTag("vis_month_previous").performClick()
  compose.onNodeWithTag("vis_pick_2024-01-31").assertIsEnabled()
  compose.onNodeWithTag("vis_month_previous").performClick()
  compose.onNodeWithTag("calendar_month").assertTextEquals("December 2023")
  compose.onNodeWithTag("vis_month_next").performClick()
  compose.onNodeWithTag("vis_month_next").performClick()
  compose.onNodeWithTag("vis_month_next").performClick()
  compose.onNodeWithTag("vis_pick_2024-03-01").assertIsNotSelected()
  compose.onNodeWithTag("calendar_today_dot", useUnmergedTree = true).assertIsDisplayed()
  compose.onNodeWithTag("calendar_cancel").performClick()
  compose.onNodeWithTag("calendar_month").assertDoesNotExist()
  compose.runOnIdle { assertEquals("2024-02-29", committed) }
 }

 @OptIn(ExperimentalTestApi::class)
 @Test fun englishCounterRejectsAnOverlongClipboardPasteWithoutChangingText() {
  lateinit var clipboard: ClipboardManager
  open("en") {
   clipboard = LocalClipboardManager.current
   var value by remember { mutableStateOf("áñ") }
   ClinicalTextField(value, { value = it }, "Clinical details", "Details", "limited", 5, true, null, multiline = true)
  }
  compose.onNodeWithTag("limited_count").assertTextEquals("2/5")
  compose.runOnIdle { clipboard.setText(AnnotatedString("abcdef")) }
  compose.onNodeWithTag("limited").performClick().performKeyInput {
   withKeyDown(Key.CtrlLeft) { pressKey(Key.V) }
  }
  compose.onNodeWithText(context.getString(R.string.cl_text_rejected, 5)).assertExists()
  compose.onNodeWithTag("limited_count").assertTextEquals("2/5")
  compose.runOnIdle { clipboard.setText(AnnotatedString("éñü")) }
  compose.onNodeWithTag("limited").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.V) } }
  compose.onNodeWithTag("limited_count").assertTextEquals("5/5")
  compose.onNodeWithText(context.getString(R.string.cl_text_rejected, 5)).assertDoesNotExist()
 }

 @Test fun ownerOpensFourthRecentInstructionOnlyFromTheFullList() {
  val fake = Fake()
  val base = DebugLivestockRepository()
  val animal = base.animalsForTest()
  val rows = (1..4).map { index ->
   RecentCare(animal, "Luna", CareSummary("care-" + index, "Clinical QA " + index, "QA Vet", "2020-02-29", "Summary " + index))
  }
  val repo = object : LinkingRepository by fake {
   override val recentCareEnabled = true
   override suspend fun recentCare(page: Int, size: Int) = RecentCarePage(rows.take(size), rows.size > size)
   override suspend fun care(id: String, animalId: String): BasicCare {
    val row = rows.single { it.summary.id == id && it.animalId == animalId }.summary
    return BasicCare(row.id, animalId, row.title, "Fourth record details", row.date, DebugLinkingRepository.VET, row.vetName)
   }
  }
  open("en") {
   val vm = remember { LivestockViewModel(base) }
   DisposableEffect(vm) { vm.start(); onDispose { vm.close() } }
   LivestockShell(vm, Profile(base.owner, "qa@example.invalid", "QA", "Owner", Role.GANADERO), {}, repo)
  }
  compose.onNodeWithText("Clinical QA 1").performScrollTo().assertIsDisplayed()
  compose.onNodeWithText("Clinical QA 4").assertDoesNotExist()
  compose.onNodeWithText(text(R.string.care_view_all)).performScrollTo().performClick()
  compose.onNodeWithText("Clinical QA 4").performScrollTo().performClick()
  compose.onNodeWithText("Fourth record details").performScrollTo().assertIsDisplayed()
  compose.onNodeWithTag("care_edit").assertDoesNotExist()
 }

}
