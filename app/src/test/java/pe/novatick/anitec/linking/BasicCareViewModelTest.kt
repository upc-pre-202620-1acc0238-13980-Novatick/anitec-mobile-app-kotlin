package pe.novatick.anitec.linking
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Test
import org.junit.Assert.*
import pe.novatick.anitec.R
import java.time.Instant
import java.util.TimeZone
import pe.novatick.anitec.features.auth.domain.*
import pe.novatick.anitec.features.linking.domain.*
import pe.novatick.anitec.features.linking.presentation.*
import pe.novatick.anitec.features.livestock.domain.*

@OptIn(ExperimentalCoroutinesApi::class)
class BasicCareViewModelTest {
 private open class Fake:LinkingRepository {
  var calls=0;var fail=false;var gate:CompletableDeferred<Unit>?=null
  override suspend fun createCare(farmerId:String,input:NewBasicCare):BasicCare{calls++;gate?.await();if(fail)throw AuthFailure(AuthProblem.NETWORK);return BasicCare("care",input.animalId,input.title,input.description,input.date,"vet","Vet")}
  override suspend fun care(id:String,animalId:String):BasicCare{if(fail)throw AuthFailure(AuthProblem.FORBIDDEN,403);return BasicCare(id,animalId,"Control","Description","2020-01-01","vet","Vet")}
  override suspend fun links()=emptyList<VetLink>();override suspend fun invite(email:String,language:String):Invitation=error("unused");override suspend fun pending()=emptyList<PendingInvitation>();override suspend fun respond(id:String,accept:Boolean):Invitation=error("unused");override suspend fun farmers()=emptyList<LinkedFarmer>();override suspend fun capacity():LinkCapacity=error("unused");override suspend fun revoke(id:String){}
 }
 private fun fill(vm:BasicCareViewModel){vm.begin("owner","60000000-0000-4000-8000-000000000001");vm.title("Control");vm.description("Description");vm.date("2020-02-29")}
 @Test fun validatesCivilDatesRequiredFieldsAnd150CharacterBoundary(){val input=NewBasicCare("60000000-0000-4000-8000-000000000001","x".repeat(150),"Description","2020-02-29");assertTrue(careInputValid(input,"2020-02-29"));assertFalse(careInputValid(input.copy(title="x".repeat(151)),"2020-02-29"));assertFalse(careInputValid(input.copy(description=" "),"2020-02-29"));assertFalse(careInputValid(input.copy(date="2021-02-29"),"2022-01-01"));assertFalse(careInputValid(input,"2020-02-28"))}
 @Test fun doubleTapConfirmsOnlyAfterSingleWrite()=runTest{val f=Fake();f.gate=CompletableDeferred();val vm=BasicCareViewModel(f,Role.VETERINARIO,StandardTestDispatcher(testScheduler));fill(vm);vm.save();vm.save();runCurrent();assertEquals(1,f.calls);assertNull(vm.state.value.saved);f.gate!!.complete(Unit);advanceUntilIdle();assertEquals("care",vm.state.value.saved!!.id);vm.close()}
 @Test fun uncertainWriteStaysLockedWithoutAutomaticRetry()=runTest{val f=Fake();f.fail=true;val vm=BasicCareViewModel(f,Role.VETERINARIO,StandardTestDispatcher(testScheduler));fill(vm);vm.save();advanceUntilIdle();assertTrue(vm.state.value.uncertain);vm.save();vm.begin("owner","other");advanceUntilIdle();assertEquals(1,f.calls);assertNull(vm.state.value.saved);vm.close()}
 @Test fun ownerCannotSaveButCanReadAndFailedRefreshClearsDetail()=runTest{val f=Fake();val vm=BasicCareViewModel(f,Role.GANADERO,StandardTestDispatcher(testScheduler));fill(vm);vm.save();advanceUntilIdle();assertEquals(0,f.calls);assertEquals(403,vm.state.value.error!!.status);vm.read("care","animal");advanceUntilIdle();assertNotNull(vm.state.value.detail);f.fail=true;vm.read("care","animal");advanceUntilIdle();assertNull(vm.state.value.detail);assertEquals(403,vm.state.value.readError!!.status);vm.close()}
 @Test fun lateCompletionAfterLogoutCannotRestoreData()=runTest{val f=Fake();f.gate=CompletableDeferred();val vm=BasicCareViewModel(f,Role.VETERINARIO,StandardTestDispatcher(testScheduler));fill(vm);vm.save();runCurrent();vm.close();f.gate!!.complete(Unit);advanceUntilIdle();assertNull(vm.state.value.saved);assertEquals("",vm.state.value.animalId)}
 @Test fun validationAndDefiniteRejectionPermitOnlyExplicitCorrectedSubmission()=runTest {
  var rejected=true
  val f=object:Fake(){override suspend fun createCare(farmerId:String,input:NewBasicCare):BasicCare{if(rejected){calls++;throw AuthFailure(AuthProblem.SERVER,400)};return super.createCare(farmerId,input)}}
  val vm=BasicCareViewModel(f,Role.VETERINARIO,StandardTestDispatcher(testScheduler))
  fill(vm);vm.title(" ");vm.save();advanceUntilIdle();assertEquals(0,f.calls)
  vm.title("Control");vm.save();advanceUntilIdle();assertEquals(1,f.calls);assertFalse(vm.state.value.uncertain);assertNull(vm.state.value.saved)
  rejected=false;vm.description("Corrected");assertNull(vm.state.value.error);vm.save();advanceUntilIdle()
  assertEquals(2,f.calls);assertEquals("Corrected",vm.state.value.saved!!.description);vm.close()
 }
 @Test fun uncertainSaveStillAllowsReadOnlyReconciliationWithoutUnlockingPost()=runTest {
  val f=object:Fake(){override suspend fun createCare(farmerId:String,input:NewBasicCare):BasicCare{calls++;throw AuthFailure(AuthProblem.NETWORK)}}
  val vm=BasicCareViewModel(f,Role.VETERINARIO,StandardTestDispatcher(testScheduler));fill(vm);vm.save();advanceUntilIdle()
  vm.read("care","60000000-0000-4000-8000-000000000001");advanceUntilIdle();assertNotNull(vm.state.value.detail)
  assertTrue(vm.state.value.uncertain);vm.save();advanceUntilIdle();assertEquals(1,f.calls);assertNull(vm.state.value.saved);vm.close()
 }
 @Test fun successfulSaveRefreshesLatestCareFromRepositoryInsteadOfInventingHistory()=runTest {
  var record:BasicCare?=null;var reads=0
  val f=object:Fake(){
   override suspend fun createCare(farmerId:String,input:NewBasicCare)=super.createCare(farmerId,input).also{record=it}
   override suspend fun animal(farmerId:String,animalId:String):AnimalDetail{reads++;return AnimalDetail(animalId,"AN-001","QA","Bovino","species",AnimalSex.HEMBRA,null,null,AnimalStatus.ACTIVO,"farm","Farm",0,null,record?.let{listOf(CareSummary(it.id,it.title,it.vetName,it.date,it.description))} ?: emptyList())}
  }
  val dispatcher=StandardTestDispatcher(testScheduler);val care=BasicCareViewModel(f,Role.VETERINARIO,dispatcher);val linked=LinkingViewModel(f,Role.VETERINARIO,dispatcher)
  fill(care);linked.readAnimal("owner",care.state.value.animalId);advanceUntilIdle();assertTrue(linked.state.value.animal.value!!.recentCare!!.isEmpty())
  care.save();advanceUntilIdle();assertNotNull(care.state.value.saved)
  // The navigation success callback consumes the result, refreshes the animal, and returns to its profile.
  care.consumeSaved();linked.readAnimal("owner",care.state.value.animalId);assertNull(linked.state.value.animal.value);advanceUntilIdle()
  assertEquals("care",linked.state.value.animal.value!!.recentCare!!.single().id);assertEquals(1,f.calls);assertEquals(2,reads);assertNull(care.state.value.saved)
  care.close();linked.close()
 }
 @Test fun lateReadIgnoringCancellationCannotCrossAccountDisposal()=runTest {
  val gate=CompletableDeferred<Unit>();val f=object:Fake(){override suspend fun care(id:String,animalId:String):BasicCare{withContext(NonCancellable){gate.await()};return super.care(id,animalId)}}
  val dispatcher=StandardTestDispatcher(testScheduler);val old=BasicCareViewModel(f,Role.VETERINARIO,dispatcher);old.read("care","old-animal");runCurrent();old.close()
  val next=BasicCareViewModel(f,Role.GANADERO,dispatcher);gate.complete(Unit);advanceUntilIdle()
  assertEquals(BasicCareState(),old.state.value);assertEquals(BasicCareState(),next.state.value);next.close()
 }
 @Test fun historyRetryDistinguishesDenialFromEmptyAndSaveInvalidatesSnapshot()=runTest {
  var denied=true
  val f=object:Fake(){
   override suspend fun medicalHistory(animalId:String):List<CareSummary>{
    if(denied)throw AuthFailure(AuthProblem.FORBIDDEN,403)
    return if(calls==0)emptyList() else listOf(CareSummary("care","Control","V","2020-02-29","Description"))
   }
  }
  val vm=BasicCareViewModel(f,Role.VETERINARIO,StandardTestDispatcher(testScheduler))
  fill(vm)
  val animal=vm.state.value.animalId
  vm.readHistory(animal);advanceUntilIdle()
  assertNull(vm.history.value.result.value)
  assertEquals(403,vm.history.value.result.error!!.status)
  denied=false
  vm.readHistory(animal);advanceUntilIdle()
  assertEquals(emptyList<CareSummary>(),vm.history.value.result.value)
  vm.save();advanceUntilIdle();vm.consumeSaved()
  assertNull(vm.history.value.animalId)
  vm.readHistory(animal);advanceUntilIdle()
  assertEquals("care",vm.history.value.result.value!!.single().id)
  vm.close()
 }
 @Test fun supersededAndClosedHistoryReadsCannotPublishOldData()=runTest {
  val gate=CompletableDeferred<Unit>()
  val f=object:Fake(){
   override suspend fun medicalHistory(animalId:String):List<CareSummary>{
    if(animalId!="current")withContext(NonCancellable){gate.await()}
    return listOf(CareSummary(animalId,animalId,"V","2020-02-29","Test"))
   }
  }
  val vm=BasicCareViewModel(f,Role.GANADERO,StandardTestDispatcher(testScheduler))
  vm.readHistory("old");runCurrent()
  vm.readHistory("current");runCurrent()
  gate.complete(Unit);advanceUntilIdle()
  assertEquals("current",vm.history.value.result.value!!.single().id)
  vm.readHistory("stale");vm.close();advanceUntilIdle()
  assertEquals(BasicCareViewModel.History(),vm.history.value)
 }
 @Test fun changingFarmerClearsSelectionAndRejectsStaleInventory()=runTest {
  val oldGate=CompletableDeferred<Unit>()
  val firstAnimal="60000000-0000-4000-8000-000000000001"
  val secondAnimal="60000000-0000-4000-8000-000000000002"
  val f=object:Fake() {
   var storedOwner:String?=null
   override suspend fun farmers()=listOf(LinkedFarmer("first","First",1,emptyList()),LinkedFarmer("second","Second",1,emptyList()),LinkedFarmer("slow","Slow",1,emptyList()))
   override suspend fun animals(farmerId:String):Inventory {
    if(farmerId=="slow") withContext(NonCancellable){oldGate.await()}
    val key=if(farmerId=="second") secondAnimal else firstAnimal
    return Inventory(1,listOf(AnimalSummary(key,"QA","QA","Bovino","species",AnimalStatus.ACTIVO,"farm",farmerId,1)),mapOf("farm" to "Finca QA"))
   }
   override suspend fun createCare(farmerId:String,input:NewBasicCare):BasicCare {
    storedOwner=farmerId
    return super.createCare(farmerId,input)
   }
  }
  val vm=BasicCareViewModel(f,Role.VETERINARIO,StandardTestDispatcher(testScheduler))
  vm.begin("","");advanceUntilIdle()
  vm.title("Control");vm.description("Atención clínica")
  vm.chooseFarmer("first");advanceUntilIdle()
  vm.chooseAnimal(firstAnimal);assertEquals(firstAnimal,vm.state.value.animalId)
  vm.chooseFarmer("slow");runCurrent();assertEquals("",vm.state.value.animalId)
  vm.save();assertEquals(0,f.calls)
  vm.chooseFarmer("second");advanceUntilIdle()
  oldGate.complete(Unit);advanceUntilIdle()
  assertEquals(secondAnimal,vm.selection.value.inventory.value!!.content.single().id)
  assertEquals("Finca QA",vm.selection.value.inventory.value!!.farmNames["farm"])
  vm.chooseAnimal(firstAnimal);assertEquals("",vm.state.value.animalId)
  vm.chooseAnimal(secondAnimal);vm.save();vm.save();advanceUntilIdle()
  assertEquals("second",f.storedOwner);assertEquals(secondAnimal,vm.state.value.saved!!.animalId);assertEquals(1,f.calls)
  vm.close()
 }
 @Test fun editableDraftSendsOneSnapshotAndRespectsCareItemLimit() = runTest {
  var sent: NewBasicCare? = null
  val repo = object : Fake() {
   override val clinicalWritesEnabled = true
   override suspend fun createCare(farmerId: String, input: NewBasicCare): BasicCare {
    sent = input
    return super.createCare(farmerId, input)
   }
  }
  val vm = BasicCareViewModel(repo, Role.VETERINARIO, StandardTestDispatcher(testScheduler))
  fill(vm)
  assertFalse(vm.treatment(null, CareTreatment("Test", "2021-02-29", "Invalid date")))
  assertTrue(vm.treatment(null, CareTreatment("First", "2020-02-29", "Clean")))
  assertTrue(vm.treatment(0, CareTreatment("Updated", "2020-02-29", "Clean")))
  assertTrue(vm.vaccination(null, CareVaccination("A", "2020-02-29", "Optional")))
  assertTrue(vm.vaccination(null, CareVaccination("B", "2020-02-29")))
  vm.removeVaccination(0)
  repeat(50) { assertTrue(vm.draftCareItem(null, "Item " + it)) }
  assertFalse(vm.draftCareItem(null, "Overflow"))
  assertFalse(vm.draftCareItem(0, "a".repeat(4001)))
  vm.removeCareItem(0)
  assertTrue(vm.draftCareItem(null, "Replacement"))
  assertEquals(0, repo.calls)
  vm.save()
  vm.save()
  advanceUntilIdle()
  assertEquals(1, repo.calls)
  assertEquals("Updated", sent!!.draft.treatments.single().description)
  assertNull(sent!!.draft.vaccinations.single().observations)
  assertEquals(50, sent!!.draft.careItems.size)
  assertEquals("Replacement", sent!!.draft.careItems.last())
  vm.close()
 }

 @Test fun uncertainCareItemIsLockedAcrossReopeningAndReadOnlyRolesNeverWrite() = runTest {
  val repo = object : Fake() {
   override val clinicalWritesEnabled = true
   override suspend fun care(id: String, animalId: String) = super.care(id, animalId).copy(version = 0)
   override suspend fun careItems(attentionId: String) = emptyList<CareItem>()
   override suspend fun addCareItem(attentionId: String, animalId: String, content: String): CareItem {
    calls++
    throw AuthFailure(AuthProblem.NETWORK)
   }
  }
  val dispatcher = StandardTestDispatcher(testScheduler)
  val author = BasicCareViewModel(repo, Role.VETERINARIO, dispatcher, profileId = "vet")
  val other = BasicCareViewModel(repo, Role.VETERINARIO, dispatcher, profileId = "other")
  val owner = BasicCareViewModel(repo, Role.GANADERO, dispatcher, profileId = "vet")
  for (vm in listOf(other, owner)) {
   vm.readCareItems("animal", "care")
   advanceUntilIdle()
   assertFalse(vm.careItems.value.canAdd)
   vm.addCareItem("Monitor")
  }
  author.readCareItems("animal", "care")
  advanceUntilIdle()
  assertTrue(author.careItems.value.canAdd)
  author.addCareItem("Monitor")
  author.addCareItem("Monitor")
  advanceUntilIdle()
  assertTrue(author.careItems.value.uncertain)
  author.readCareItems("animal", "care")
  advanceUntilIdle()
  assertTrue(author.careItems.value.uncertain)
  author.addCareItem("Monitor")
  advanceUntilIdle()
  assertEquals(1, repo.calls)
  listOf(author, other, owner).forEach { it.close() }
 }

 @Test fun limaDateAtUserQaIsOneDayBehindUtcAndLabUsesEarlierLimit() {
  val moment = Instant.parse("2026-11-30T01:02:00Z").toEpochMilli()
  assertEquals("2026-11-29", civilDateAt(moment, TimeZone.getTimeZone("America/Bogota")))
  assertEquals("2026-11-30", civilDateAt(moment, TimeZone.getTimeZone("UTC")))
  val labLimit = clinicalDateLimit(moment, "America/Lima")
  assertEquals("2026-11-29", labLimit)
  assertEquals("2026-11-30", clinicalDateLimit(moment, "UTC"))
  assertEquals("2026-11-30", clinicalDateLimit(moment, "Pacific/Kiritimati"))
  assertNull(careDateIssue("2026-11-29", labLimit))
  assertNull(careDateIssue("2026-11-28", labLimit))
  assertEquals(CareDateIssue.FUTURE, careDateIssue("2026-11-30", labLimit))
  assertFalse(CareTreatment("QA", "2026-11-30", "Test").isValid(labLimit))
  assertFalse(CareVaccination("QA", "2026-11-30").isValid(labLimit))
  assertNull(careDateIssue("2024-02-29", labLimit))
  assertNull(careDateIssue("2026-01-31", labLimit))
  assertEquals(CareDateIssue.INVALID, careDateIssue("2025-02-29", labLimit))
  assertEquals(CareDateIssue.REQUIRED, careDateIssue("", labLimit))
 }

 @Test fun bothFormsDefaultToAllowedDayAndKeepIndependentComponentDates() = runTest {
  val fake = object : Fake() { override val clinicalWritesEnabled = true }
  val moment = Instant.parse("2026-11-30T01:02:00Z").toEpochMilli()
  val vm = BasicCareViewModel(fake, Role.VETERINARIO, StandardTestDispatcher(testScheduler),
   now = { moment }, maxDateAt = { clinicalDateLimit(it, "America/Lima") })
  vm.begin("", "")
  val default = minOf(civilDateAt(moment), "2026-11-29")
  assertEquals(default, vm.state.value.date)
  vm.begin("owner", "60000000-0000-4000-8000-000000000001")
  assertEquals(default, vm.state.value.date)
  vm.title("Control")
  vm.description("QA")
  assertTrue(vm.treatment(null, CareTreatment("Válido", "2026-11-29", "Control")))
  assertTrue(vm.vaccination(null, CareVaccination("Válida", "2026-11-29")))
  vm.date("2026-11-28")
  vm.save()
  advanceUntilIdle()
  assertEquals(1, fake.calls)
  assertEquals("2026-11-28", vm.state.value.saved!!.date)
  assertEquals("2026-11-29", vm.state.value.draft.treatments.single().date)
  assertEquals("2026-11-29", vm.state.value.draft.vaccinations.single().date)
  vm.close()
 }

 @Test fun changingDateRevalidatesRowsAndAllowsIndependentCorrectionsBeforeOnePost() = runTest {
  var maxDate = "2026-11-30"
  val fake = object : Fake() { override val clinicalWritesEnabled = true }
  val vm = BasicCareViewModel(fake, Role.VETERINARIO, StandardTestDispatcher(testScheduler), maxDateAt = { maxDate })
  fill(vm)
  assertTrue(vm.treatment(null, CareTreatment("Detalle", "2026-11-30", "Limpieza")))
  assertTrue(vm.vaccination(null, CareVaccination("Vacuna", "2026-11-30")))
  assertTrue(vm.draftCareItem(null, "Monitorear"))
  vm.date("2026-11-29")
  maxDate = "2026-11-29"
  vm.save()
  advanceUntilIdle()
  assertEquals(0, fake.calls)
  assertEquals(
   mapOf("treatments[0]" to R.string.cl_treatment_date_error, "vaccinations[0]" to R.string.cl_vaccine_date_error),
   careFormErrors(vm.state.value, maxDate),
  )
  assertTrue(vm.treatment(0, CareTreatment("Detalle", "2026-11-29", "Limpieza")))
  assertEquals(setOf("vaccinations[0]"), careFormErrors(vm.state.value, maxDate).keys)
  assertTrue(vm.vaccination(0, CareVaccination("Vacuna", "2026-11-29")))
  assertTrue(careFormErrors(vm.state.value, maxDate).isEmpty())
  vm.save()
  vm.save()
  advanceUntilIdle()
  assertEquals(1, fake.calls)
  assertEquals(listOf("Monitorear"), vm.state.value.draft.careItems)
  vm.close()
 }

 @Test fun validationIssuesAreSpecificForRequiredFieldsLimitsAndServerRows() {
  val base = BasicCareState(animalId = "60000000-0000-4000-8000-000000000001",
   date = "2026-11-30", title = "x".repeat(151))
  assertEquals(
   mapOf("attentionDate" to R.string.care_date_future, "title" to R.string.care_title_limit,
    "description" to R.string.care_description_required),
   careFormErrors(base, "2026-11-29"),
  )
  assertEquals(R.string.care_title_required, careFormErrors(base.copy(title = ""), "2026-11-29")["title"])
  val rejection = AuthFailure(AuthProblem.SERVER, 400, "VALIDATION_ERROR",
   listOf("vaccinations[1].appliedDate" to "no puede ser futura"))
  val input = base.copy(date = "2026-11-29", title = "Control", description = "QA", error = rejection,
   draft = ClinicalDraft(vaccinations = List(2) { CareVaccination("Vacuna", "2026-11-29") }))
  assertEquals(mapOf("vaccinations[1]" to R.string.cl_vaccine_date_error), careFormErrors(input, "2026-11-29"))
 }

 @Test fun clinicalTextBoundariesPreserveExistingTextAndMatchWriteValidation() {
  val text = "á".repeat(150)
  val limits = ClinicalTextLimits
  assertTrue(limits.acceptsEdit("", text, limits.SHORT))
  assertFalse(limits.acceptsEdit(text, text + "ñ", limits.SHORT))
  assertFalse(limits.acceptsEdit("nota", "é".repeat(2001), limits.ATTENTION_DESCRIPTION))
  assertTrue(limits.acceptsEdit("x".repeat(2002), "x".repeat(2001), limits.ATTENTION_DESCRIPTION))
  assertFalse(limits.acceptsEdit("x".repeat(2001), "x".repeat(2002), limits.ATTENTION_DESCRIPTION))
  val day = "2026-11-29"
  val input = NewBasicCare("60000000-0000-4000-8000-000000000001", text, "á".repeat(2000), day)
  assertTrue(careInputValid(input, day))
  assertFalse(careInputValid(input.copy(description = input.description + "ñ"), day))
  assertFalse(careInputValid(input.copy(description = " "), day))
  val treatment = CareTreatment("é".repeat(1000), day, text)
  assertTrue(treatment.isValid(day))
  assertFalse(treatment.copy(description = treatment.description + "ñ").isValid(day))
  val vaccine = CareVaccination(text, day, "ü".repeat(4000))
  assertTrue(vaccine.isValid(day))
  assertTrue(vaccine.copy(observations = null).isValid(day))
  assertFalse(vaccine.copy(observations = vaccine.observations + "ñ").isValid(day))
  assertTrue(careItemValid("ñ".repeat(4000)))
  assertFalse(careItemValid("ñ".repeat(4001)))
  assertFalse(careItemValid(""))
 }

 @Test fun recentCareLoadsThreeForHomeAndDeduplicatesAcrossPagesInServerOrder() = runTest {
  var sizeOfPreview = 0
  val calls = mutableListOf<Pair<Int, Int>>()
  fun row(id: Int) = RecentCare("animal", "Luna", CareSummary(id.toString(), "QA", "Vet", "2020-02-29", "Care"))
  val repo = object : Fake() {
   override val recentCareEnabled = true
   override suspend fun recentCare(page: Int, size: Int): RecentCarePage {
    calls += page to size
    return if (size == 3) RecentCarePage((1..sizeOfPreview).map(::row), false)
    else if (page == 0) RecentCarePage((1..20).map(::row), true)
    else RecentCarePage(listOf(row(20), row(21)), false)
   }
  }
  val vm = RecentCareViewModel(repo, StandardTestDispatcher(testScheduler))
  for (count in listOf(0, 1, 3)) {
   sizeOfPreview = count
   vm.preview()
   advanceUntilIdle()
   assertEquals(count, vm.preview.value.rows.size)
  }
  vm.all(); advanceUntilIdle()
  vm.more(); advanceUntilIdle()
  assertEquals((1..21).map(Int::toString), vm.full.value.rows.map { it.summary.id })
  assertFalse(vm.full.value.hasNext)
  assertEquals(listOf(0 to 3, 0 to 3, 0 to 3, 0 to 20, 1 to 20), calls)
  vm.close()
  assertTrue(vm.full.value.rows.isEmpty())
 }

 @Test fun recentCareResumeCoalescesPendingReadsAndKeepsDataOnTransientFailure()=runTest {
  val oldRead=CompletableDeferred<Unit>()
  val entry=RecentCare("animal","Luna QA",CareSummary("care","Control","QA Vet","2026-11-30","Observar"))
  var reads=0
  var offline=false
  val repository=object:Fake() {
   override val recentCareEnabled=true
   override suspend fun recentCare(page:Int,size:Int):RecentCarePage {
    reads++
    if (reads==1) {
     oldRead.await()
     return RecentCarePage(emptyList(),false)
    }
    if (offline) throw AuthFailure(AuthProblem.NETWORK)
    return RecentCarePage(listOf(entry),false)
   }
  }
  val vm=RecentCareViewModel(repository,StandardTestDispatcher(testScheduler))
  vm.resumed();runCurrent()
  repeat(4){vm.resumed()}
  assertEquals(1,reads)
  oldRead.complete(Unit);advanceUntilIdle()
  assertEquals(2,reads)
  assertEquals(listOf(entry),vm.preview.value.rows)
  offline=true
  vm.preview();assertEquals(listOf(entry),vm.preview.value.rows)
  advanceUntilIdle()
  assertEquals(AuthProblem.NETWORK,vm.preview.value.error?.problem)
  assertEquals(listOf(entry),vm.preview.value.rows)
  vm.close()
 }

}
