package pe.novatick.anitec.linking
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Test
import org.junit.Assert.*
import pe.novatick.anitec.features.auth.domain.*
import pe.novatick.anitec.features.linking.domain.*
import pe.novatick.anitec.features.linking.presentation.*
@OptIn(ExperimentalCoroutinesApi::class)
class LinkingViewModelTest {
 private open class Fake:LinkingRepository {
  var calls=0;var gate:CompletableDeferred<Unit>?=null
  override suspend fun links()=emptyList<VetLink>()
  override suspend fun pending()=emptyList<PendingInvitation>()
  override suspend fun farmers()=emptyList<LinkedFarmer>()
  override suspend fun capacity()=LinkCapacity("vet",3,0,0)
  override suspend fun invite(email:String,language:String):Invitation {calls++;gate?.await();return Invitation("i",email,"PENDIENTE","UNCONFIRMED","2026-11-11T12:00:00Z")}
  override suspend fun respond(id:String,accept:Boolean)=Invitation(id,"email","ACEPTADA","UNCONFIRMED","date")
  override suspend fun revoke(id:String){}
 }
 @Test fun doubleTapDispatchesOnceAndOnlyServerConfirmationIsSuccess()=runTest {
  val f=Fake();f.gate=CompletableDeferred();val vm=LinkingViewModel(f,Role.GANADERO,StandardTestDispatcher(testScheduler));vm.invite("a@b.invalid","es");vm.invite("a@b.invalid","es");runCurrent();assertEquals(1,f.calls);assertNull(vm.state.value.sent);f.gate!!.complete(Unit);advanceUntilIdle();assertEquals("unconfirmed",vm.state.value.notice);assertTrue(vm.state.value.links.value!!.isEmpty());vm.close()
 }
 @Test fun uncertainPostBlocksAnotherAttemptAndDoesNotPretendSaved()=runTest {
  val f=object:Fake(){override suspend fun invite(email:String,language:String):Invitation{calls++;throw AuthFailure(AuthProblem.NETWORK)}}
  val vm=LinkingViewModel(f,Role.GANADERO,StandardTestDispatcher(testScheduler));vm.invite("a@b.invalid","es");advanceUntilIdle();vm.invite("a@b.invalid","es");advanceUntilIdle();assertEquals(1,f.calls);assertTrue(vm.state.value.uncertain);assertNull(vm.state.value.sent);vm.close()
 }
 @Test fun queriesAreIndependentAndFailureIsNotEmpty()=runTest {
  val f=object:Fake(){override suspend fun pending():List<PendingInvitation>{throw AuthFailure(AuthProblem.FORBIDDEN,403)}}
  val vm=LinkingViewModel(f,Role.VETERINARIO,StandardTestDispatcher(testScheduler));vm.refresh();advanceUntilIdle();assertNull(vm.state.value.pending.value);assertEquals(403,vm.state.value.pending.error!!.status);assertEquals(3,vm.state.value.capacity.value!!.allowed);vm.close()
 }
 @Test fun disposalErasesDataEvenWhenLateResponseIgnoresCancellation()=runTest {
  val f=object:Fake(){override suspend fun invite(email:String,language:String):Invitation {withContext(NonCancellable){gate?.await()};return super.invite(email,language)}}
  f.gate=CompletableDeferred();val vm=LinkingViewModel(f,Role.GANADERO,StandardTestDispatcher(testScheduler));vm.invite("a@b.invalid","es");runCurrent();vm.close();f.gate!!.complete(Unit);advanceUntilIdle();assertEquals(LinkingState(),vm.state.value)
 }
 @Test fun refreshClearsPreviouslyAuthorizedDetailWhenAccessFails()=runTest {
  var denied=false
  val f=object:Fake(){override suspend fun farmers():List<LinkedFarmer>{if(denied)throw AuthFailure(AuthProblem.FORBIDDEN,403);return listOf(LinkedFarmer("f","Farmer",1,emptyList()))}}
  val vm=LinkingViewModel(f,Role.VETERINARIO,StandardTestDispatcher(testScheduler));vm.refresh();advanceUntilIdle();assertNotNull(vm.state.value.farmers.value);denied=true;vm.refresh();advanceUntilIdle();assertNull(vm.state.value.farmers.value);vm.close()
 }
 @Test fun farmerNeverQueriesVetOnlyResources()=runTest {
  val f=object:Fake(){override suspend fun pending():List<PendingInvitation>{error("Wrong role")};override suspend fun farmers():List<LinkedFarmer>{error("Wrong role")};override suspend fun capacity():LinkCapacity{error("Wrong role")}}
  val vm=LinkingViewModel(f,Role.GANADERO,StandardTestDispatcher(testScheduler));vm.refresh();advanceUntilIdle();assertNull(vm.state.value.pending.error);assertNotNull(vm.state.value.links.value);vm.close()
 }
 @Test fun oldFarmerResponseCannotReplaceNewFarmerOrSurviveLogout()=runTest {
  val gate=CompletableDeferred<Unit>()
  val f=object:Fake(){override suspend fun farms(farmerId:String):List<pe.novatick.anitec.features.livestock.domain.Farm>{if(farmerId=="old")withContext(NonCancellable){gate.await()};return listOf(pe.novatick.anitec.features.livestock.domain.Farm(farmerId,farmerId,null,farmerId,"date"))}}
  val vm=LinkingViewModel(f,Role.VETERINARIO,StandardTestDispatcher(testScheduler));vm.readFarms("old");runCurrent();vm.readFarms("new");runCurrent();gate.complete(Unit);advanceUntilIdle();assertEquals("new",vm.state.value.farms.value!!.single().name);vm.close();assertEquals(LinkingState(),vm.state.value)
 }
 @Test fun deniedInventoryRefreshClearsPreviousAnimals()=runTest {
  var denied=false
  val f=object:Fake(){override suspend fun animals(farmerId:String):pe.novatick.anitec.features.livestock.domain.Inventory{if(denied)throw AuthFailure(AuthProblem.FORBIDDEN,403);return pe.novatick.anitec.features.livestock.domain.Inventory(0,emptyList())}}
  val vm=LinkingViewModel(f,Role.VETERINARIO,StandardTestDispatcher(testScheduler));vm.readAnimals("owner");advanceUntilIdle();assertNotNull(vm.state.value.animals.value);denied=true;vm.readAnimals("owner");advanceUntilIdle();assertNull(vm.state.value.animals.value);assertEquals(403,vm.state.value.animals.error!!.status);vm.close()
 }
 @Test fun observationResponsesCannotCrossAnimalOwnerOrLogout()=runTest {
  val gate=CompletableDeferred<Unit>()
  val f=object:Fake(){override suspend fun observations(farmerId:String,animalId:String):List<pe.novatick.anitec.features.livestock.domain.AnimalObservation>{if(animalId=="old")withContext(NonCancellable){gate.await()};return listOf(pe.novatick.anitec.features.livestock.domain.AnimalObservation(animalId,farmerId,null,null))}}
  val vm=LinkingViewModel(f,Role.VETERINARIO,StandardTestDispatcher(testScheduler));vm.readObservations("first","old");runCurrent();vm.readObservations("second","new");runCurrent();gate.complete(Unit);advanceUntilIdle();assertEquals("second",vm.state.value.observations.value!!.single().text);vm.close();assertEquals(LinkingState(),vm.state.value)
 }
 @Test fun observationFailureClearsPreviousHistoryAndDoesNotPretendEmpty()=runTest {
  var failed=false
  val f=object:Fake(){override suspend fun observations(farmerId:String,animalId:String):List<pe.novatick.anitec.features.livestock.domain.AnimalObservation>{if(failed)throw AuthFailure(AuthProblem.FORBIDDEN,403);return emptyList()}}
  val vm=LinkingViewModel(f,Role.VETERINARIO,StandardTestDispatcher(testScheduler));vm.readObservations("f","a");advanceUntilIdle();assertNotNull(vm.state.value.observations.value);failed=true;vm.readObservations("f","a");assertNull(vm.state.value.observations.value);advanceUntilIdle();assertEquals(403,vm.state.value.observations.error!!.status);vm.close()
 }
 @Test fun noticeConsumptionDoesNotDismissLaterOperation(){
  val vm=LinkingViewModel(Fake(),Role.VETERINARIO,Dispatchers.Unconfined);vm.respond("id",false);vm.consumeNotice("accepted");assertEquals("rejected",vm.state.value.notice);vm.consumeNotice("rejected");assertNull(vm.state.value.notice);vm.close()
 }
 @Test fun todayReadCannotReturnOldDayDataOrSurviveLogout()=runTest {
  val gate=CompletableDeferred<Unit>()
  val f=object:Fake(){override suspend fun todayVisits(day:VisitDay):List<HomeVisit>{if(day.start==0L)withContext(NonCancellable){gate.await()};return listOf(HomeVisit("id",null,"QA",day.start,"PROGRAMADA",null))}}
  val vm=LinkingViewModel(f,Role.VETERINARIO,StandardTestDispatcher(testScheduler));vm.readToday(VisitDay(0,1));runCurrent();vm.readToday(VisitDay(1,2));runCurrent();gate.complete(Unit);advanceUntilIdle();assertEquals(1L,vm.state.value.today.value!!.single().time);vm.close();assertEquals(LinkingState(),vm.state.value)
 }

 @Test fun repeatedRefreshCoalescesAndAcceptanceRefreshesWithoutSuccessBanner()=runTest {
  val gate=CompletableDeferred<Unit>()
  var reads=0
  var accepted=false
  val repo=object:Fake() {
   override suspend fun farmers():List<LinkedFarmer>{
    reads++
    val snapshot=accepted
    if (reads==1) gate.await()
    return if (snapshot) listOf(LinkedFarmer("f","QA",1,emptyList())) else emptyList()
   }
   override suspend fun respond(id:String,accept:Boolean):Invitation {
    accepted=accept
    return super.respond(id,accept)
   }
  }
  val vm=LinkingViewModel(repo,Role.VETERINARIO,StandardTestDispatcher(testScheduler))
  vm.refresh();runCurrent()
  repeat(8){vm.refresh()}
  vm.respond("id",true);runCurrent()
  assertEquals(1,reads)
  assertNull(vm.state.value.notice)
  gate.complete(Unit);advanceUntilIdle()
  assertEquals(2,reads)
  assertEquals("f",vm.state.value.farmers.value!!.single().id)
  assertFalse(vm.state.value.refreshing)
  assertNull(vm.state.value.notice)
  vm.close()
 }

}
