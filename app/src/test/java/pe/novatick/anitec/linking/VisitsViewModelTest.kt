package pe.novatick.anitec.linking
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Test
import org.junit.Assert.*
import pe.novatick.anitec.features.auth.domain.*
import pe.novatick.anitec.features.linking.domain.*
import pe.novatick.anitec.features.linking.presentation.*
import pe.novatick.anitec.features.livestock.domain.*
import java.util.TimeZone
@OptIn(ExperimentalCoroutinesApi::class)
class VisitsViewModelTest {
 private open class Fake:LinkingRepository {
  var calls=0;var gate:CompletableDeferred<Unit>?=null;var fail=false;var denied=false
  val visits=mutableListOf<HomeVisit>()
  override suspend fun links()=emptyList<VetLink>();override suspend fun pending()=emptyList<PendingInvitation>()
  override suspend fun farmers()=listOf(LinkedFarmer("owner","Owner",1,emptyList()),LinkedFarmer("other","Other",1,emptyList()))
  override suspend fun capacity()=LinkCapacity("vet",3,1,0)
  override suspend fun invite(email:String,language:String):Invitation=error("Not used");override suspend fun respond(id:String,accept:Boolean):Invitation=error("Not used");override suspend fun revoke(id:String){}
  override suspend fun animals(farmerId:String)=Inventory(1,listOf(AnimalSummary("animal-$farmerId","QA",null,"Bovino","species",AnimalStatus.ACTIVO,"farm",farmerId,0)))
  override suspend fun todayVisits(day:VisitDay):List<HomeVisit>{if(denied)throw AuthFailure(AuthProblem.FORBIDDEN,403);return visits.filter{day.contains(it.time)}}
  override suspend fun scheduleVisit(farmerId:String,animalId:String,scheduledAt:String,reason:String):String{calls++;gate?.await();if(fail)throw AuthFailure(AuthProblem.NETWORK);visits+=HomeVisit("new",null,"Owner",visitLocalMillis("2099-01-02","10:30",TimeZone.getTimeZone("UTC"))!!,"PROGRAMADA",reason,animalId,farmerId);return "new"}
 }
 private fun vm(f:Fake,d:CoroutineDispatcher)=VisitsViewModel(f,Role.VETERINARIO,d,{0L},{TimeZone.getTimeZone("UTC")})
 private fun input(vm:VisitsViewModel){vm.reason("Control");vm.date("2099-01-02");vm.time("10:30")}
 @Test fun doubleTapSendsOnceAndUpdatesAgendaOnlyAfterConfirmation()=runTest{
  val f=Fake();f.gate=CompletableDeferred();val vm=vm(f,StandardTestDispatcher(testScheduler));vm.begin("owner","animal-owner");advanceUntilIdle();input(vm);vm.save();vm.save();runCurrent();assertEquals(1,f.calls);assertNull(vm.state.value.form.confirmed);assertFalse(vm.dismiss());f.gate!!.complete(Unit);advanceUntilIdle();assertEquals("new",vm.state.value.form.confirmed);assertEquals("new",vm.state.value.agenda.value!!.single().id);assertEquals(1L,vm.state.value.revision);vm.close()
 }
 @Test fun changingFarmerClearsPreviouslySelectedAnimal()=runTest{val f=Fake();val vm=vm(f,StandardTestDispatcher(testScheduler));vm.begin();advanceUntilIdle();vm.chooseOwner("owner");advanceUntilIdle();vm.chooseAnimal("animal-owner");vm.chooseOwner("other");assertNull(vm.state.value.form.animal);assertNull(vm.state.value.form.animals.value);advanceUntilIdle();assertEquals("animal-other",vm.state.value.form.animals.value!!.single().id);vm.close()}
 @Test fun contextualReadFailureKeepsIdsForExplicitRetryWithoutEnablingWrite()=runTest{var readFails=true;val f=object:Fake(){override suspend fun animals(farmerId:String):Inventory{if(readFails)throw AuthFailure(AuthProblem.NETWORK);return super.animals(farmerId)}};val vm=vm(f,StandardTestDispatcher(testScheduler));vm.begin("owner","animal-owner");advanceUntilIdle();assertEquals("animal-owner",vm.state.value.form.animal);input(vm);assertFalse(vm.canSave());readFails=false;vm.begin(vm.state.value.form.owner,vm.state.value.form.animal);advanceUntilIdle();input(vm);assertTrue(vm.state.value.form.fixed);assertTrue(vm.canSave());assertEquals(0,f.calls);vm.close()}
 @Test fun invalidInputAndWrongRoleCannotWrite()=runTest{val f=Fake();val vm=vm(f,StandardTestDispatcher(testScheduler));vm.begin("owner","animal-owner");advanceUntilIdle();vm.save();advanceUntilIdle();assertEquals(0,f.calls);assertTrue(vm.state.value.form.attempted);vm.close();val wrong=VisitsViewModel(f,Role.GANADERO,StandardTestDispatcher(testScheduler));wrong.begin();wrong.save();advanceUntilIdle();assertEquals(0,f.calls);assertNull(wrong.state.value.form.farmers.value);wrong.close()}
 @Test fun uncertainWriteBlocksAllAutomaticResubmissionUntilExplicitInspection()=runTest{val f=Fake();f.fail=true;val vm=vm(f,StandardTestDispatcher(testScheduler));vm.begin("owner","animal-owner");advanceUntilIdle();input(vm);vm.save();advanceUntilIdle();assertTrue(vm.state.value.form.uncertain);vm.save();vm.begin();advanceUntilIdle();assertEquals(1,f.calls);assertFalse(vm.dismiss());vm.acknowledgeUncertain();assertTrue(vm.state.value.form.uncertain);vm.checkUncertain();advanceUntilIdle();vm.acknowledgeUncertain();assertFalse(vm.state.value.form.uncertain);assertEquals(1,f.calls);vm.close()}
 @Test fun lateOwnerResponseCannotReplaceNewAnimalChoices()=runTest{val gate=CompletableDeferred<Unit>();val f=object:Fake(){override suspend fun animals(farmerId:String):Inventory{if(farmerId=="owner")withContext(NonCancellable){gate.await()};return super.animals(farmerId)}};val vm=vm(f,StandardTestDispatcher(testScheduler));vm.begin();advanceUntilIdle();vm.chooseOwner("owner");runCurrent();vm.chooseOwner("other");runCurrent();gate.complete(Unit);advanceUntilIdle();assertEquals("animal-other",vm.state.value.form.animals.value!!.single().id);vm.close()}
 @Test fun detailPermissionFailureDoesNotDisplayOldVisit()=runTest{val f=Fake();val vm=vm(f,StandardTestDispatcher(testScheduler));vm.select(HomeVisit("id",null,"Owner",0,"PROGRAMADA",null));f.denied=true;vm.loadDetail("id",VisitDay(0,1));advanceUntilIdle();assertNull(vm.state.value.detail);assertEquals(403,vm.state.value.detailError!!.status);vm.close()}
 @Test fun cancellationErasesLatePostResultAndAllSessionData()=runTest{val gate=CompletableDeferred<Unit>();val f=object:Fake(){override suspend fun scheduleVisit(farmerId:String,animalId:String,scheduledAt:String,reason:String):String{withContext(NonCancellable){gate.await()};return "late"}};val vm=vm(f,StandardTestDispatcher(testScheduler));vm.begin("owner","animal-owner");advanceUntilIdle();input(vm);vm.save();runCurrent();vm.close();gate.complete(Unit);advanceUntilIdle();assertNull(vm.state.value.form.confirmed);assertNull(vm.state.value.agenda.value);assertNull(vm.state.value.form.owner)}
 @Test fun displayStatusComparesInstantsAcrossTheLimaAndUtcDateBoundary() {
  val now = java.time.Instant.parse("2026-12-02T01:00:00Z").toEpochMilli()
  fun visit(at: String, status: String = "PROGRAMADA") =
   HomeVisit("test", "Luna", "QA", java.time.Instant.parse(at).toEpochMilli(), status, "QA", "animal", "owner")
  val zone = TimeZone.getTimeZone("America/Lima")
  val localDay = VisitDay.current(now, zone)
  val laterToday = visit("2026-12-02T02:00:00Z")
  val earlierToday = visit("2026-12-01T21:59:59Z")
  assertTrue(localDay.contains(laterToday.time))
  assertTrue(localDay.contains(earlierToday.time))
  assertEquals(VisitDisplayStatus.SCHEDULED, laterToday.displayStatus(now))
  assertEquals(VisitDisplayStatus.OVERDUE, earlierToday.displayStatus(now))
  assertEquals(VisitDisplayStatus.SCHEDULED, visit("2026-12-03T12:00:00Z").displayStatus(now))
  assertEquals(VisitDisplayStatus.OVERDUE, visit("2026-11-30T12:00:00Z").displayStatus(now))
  assertEquals(VisitDisplayStatus.OVERDUE, visit("2026-12-02T01:00:00Z").displayStatus(now))
  assertEquals(VisitDisplayStatus.COMPLETED, earlierToday.copy(status = "COMPLETADA").displayStatus(now))
  assertEquals(VisitDisplayStatus.CANCELLED, earlierToday.copy(status = "CANCELADA").displayStatus(now))
  assertTrue(earlierToday.hasCareRegistrationContext())
  assertFalse(earlierToday.copy(status = "COMPLETADA").hasCareRegistrationContext())
 }

 @Test fun registrationUsesFreshAgendaAndClearsWhenTheVisitIsCompleted() = runTest {
  val f = Fake()
  val linked = HomeVisit("linked", "Luna", "QA", 5, "PROGRAMADA", "QA", "animal", "owner")
  val vm = vm(f, StandardTestDispatcher(testScheduler))
  vm.select(linked)
  assertFalse(vm.state.value.detailVerified)
  vm.loadDetail(linked.id, VisitDay.current(linked.time))
  advanceUntilIdle()
  assertFalse(vm.state.value.detailVerified)
  assertEquals(404, vm.state.value.detailError?.status)
  f.visits.add(linked)
  vm.loadDetail(linked.id, VisitDay.current(linked.time))
  advanceUntilIdle()
  assertTrue(vm.state.value.detailVerified)
  assertTrue(vm.state.value.detail!!.hasCareRegistrationContext())
  f.visits[0] = linked.copy(status = "COMPLETADA")
  vm.careRecorded(linked)
  advanceUntilIdle()
  assertEquals("COMPLETADA", vm.state.value.detail?.status)
  assertFalse(vm.state.value.detail!!.hasCareRegistrationContext())
  assertEquals(1L, vm.state.value.revision)
  vm.close()
 }
 @Test fun uncertainRescheduleReconcilesByRealIdAndInstantWithoutRepeatingPatch() = runTest {
  val source = HomeVisit("linked", "Luna", "QA", -1, "PROGRAMADA", "QA", "animal", "owner")
  val repo = object : Fake() {
   override suspend fun rescheduleVisit(visit: HomeVisit, scheduledAt: Long): HomeVisit {
    calls++
    visits[0] = visit.copy(time = scheduledAt)
    throw AuthFailure(AuthProblem.NETWORK)
   }
  }
  repo.visits.add(source)
  val vm = vm(repo, StandardTestDispatcher(testScheduler))
  vm.select(source)
  assertFalse(vm.canReschedule())
  vm.loadDetail(source.id, VisitDay.current(source.time, TimeZone.getTimeZone("UTC")))
  advanceUntilIdle()
  vm.beginReschedule()
  vm.rescheduleDate("2099-01-02")
  vm.rescheduleTime("10:30")
  vm.saveReschedule()
  advanceUntilIdle()
  assertTrue(vm.state.value.reschedule.uncertain)
  vm.saveReschedule()
  vm.checkReschedule()
  advanceUntilIdle()
  assertEquals(1, repo.calls)
  assertEquals(repo.visits.single(), vm.state.value.reschedule.confirmed)
  assertEquals(repo.visits.single(), vm.state.value.agenda.value?.single())
  assertEquals(1L, vm.state.value.revision)
  vm.close()
 }
}
