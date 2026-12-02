package pe.novatick.anitec.features.linking.presentation
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import pe.novatick.anitec.features.auth.domain.*
import pe.novatick.anitec.features.linking.domain.*

data class LinkRead<T>(val value: T?=null,val loading: Boolean=false,val error: AuthFailure?=null)
internal fun <T> LinkRead<T>.retaining(previous: LinkRead<T>): LinkRead<T> =
 if (error?.let { it.problem==AuthProblem.NETWORK || it.status>=500 } == true)
  copy(value=previous.value) else this
data class LinkingState(
 val links: LinkRead<List<VetLink>> = LinkRead(),val pending: LinkRead<List<PendingInvitation>> = LinkRead(),
 val farmers: LinkRead<List<LinkedFarmer>> = LinkRead(),val capacity: LinkRead<LinkCapacity> = LinkRead(),
 val busy: Boolean=false,val error: AuthFailure?=null,val notice: String?=null,val uncertain: Boolean=false,
 val sent: Invitation?=null,val farmerContext: String?=null,
 val farms: LinkRead<List<pe.novatick.anitec.features.livestock.domain.Farm>> = LinkRead(),
 val animals: LinkRead<pe.novatick.anitec.features.livestock.domain.Inventory> = LinkRead(),
 val animal: LinkRead<pe.novatick.anitec.features.livestock.domain.AnimalDetail> = LinkRead(),val animalId: String?=null,
 val observations: LinkRead<List<pe.novatick.anitec.features.livestock.domain.AnimalObservation>> = LinkRead(),val observationAnimalId: String?=null,
 val today: LinkRead<List<HomeVisit>> = LinkRead(),val visitDay: VisitDay?=null) {
 val refreshing get() = links.loading || pending.loading || farmers.loading || capacity.loading
}
/** Owned by the authenticated composition; disposal cancels work and removes all account data. */
class LinkingViewModel(private val repo: LinkingRepository,val role: Role,dispatcher: CoroutineDispatcher=Dispatchers.Main.immediate) {
 private val job=SupervisorJob();private val scope=CoroutineScope(job+dispatcher)
 private val mutable=MutableStateFlow(LinkingState());val state=mutable.asStateFlow()
 private var refreshRequest: Job? = null
 private var refreshAfterWrite = false
 private val completedInvitations = mutableSetOf<String>()
 fun close(){job.cancel();mutable.value=LinkingState()}
 private var todayTicket=0L
 fun readToday(day: VisitDay=VisitDay.current()){
  if(role!=Role.VETERINARIO || !job.isActive || (state.value.today.loading && state.value.visitDay==day))return
  val ticket=++todayTicket;mutable.update {it.copy(today=if(it.visitDay==day)it.today.copy(loading=true,error=null) else LinkRead(loading=true),visitDay=day)}
  browse({repo.todayVisits(day)}){value->if(ticket==todayTicket)mutable.update {it.copy(today=value.retaining(it.today))}}
 }
 fun refresh(){
  if(!job.isActive || refreshRequest?.isActive==true)return
  val veterinarian = role == Role.VETERINARIO
  mutable.update { it.copy(links=it.links.copy(loading=true,error=null),
   pending=it.pending.copy(loading=veterinarian,error=null), farmers=it.farmers.copy(loading=veterinarian,error=null),
   capacity=it.capacity.copy(loading=veterinarian,error=null)) }
  refreshRequest = scope.launch(start = CoroutineStart.LAZY) {
   coroutineScope {
    fetch(repo::links) { s,v -> s.copy(links=v.retaining(s.links)) }
    if (veterinarian) {
     fetch(repo::pending) { s,v ->
      val pending=v.retaining(s.pending)
      s.copy(pending=pending.copy(value=pending.value?.filterNot { it.id in completedInvitations }))
     }
     fetch(repo::farmers) { s,v -> s.copy(farmers=v.retaining(s.farmers)) }
     fetch(repo::capacity) { s,v -> s.copy(capacity=v.retaining(s.capacity)) }
    }
   }
   refreshRequest = null
   if (refreshAfterWrite) {
    refreshAfterWrite = false
    refresh()
   }
  }
  refreshRequest?.start()
 }
 private fun <T> CoroutineScope.fetch(call: suspend () -> T, apply: (LinkingState, LinkRead<T>) -> LinkingState) = launch {
  val result = read(call)
  ensureActive()
  mutable.update { apply(it,result) }
 }
 private fun refreshAfterMutation() {
  if (refreshRequest?.isActive == true) refreshAfterWrite = true else refresh()
 }
 private suspend fun <T> read(call: suspend () -> T): LinkRead<T> =
  try { LinkRead(value=call()) }
  catch(e: CancellationException) { throw e }
  catch(e: AuthFailure) { LinkRead(error=e) }
  catch(_: Exception) { LinkRead(error=AuthFailure(AuthProblem.INVALID_RESPONSE)) }
 private var farmTicket=0L;private var animalListTicket=0L;private var animalTicket=0L;private var observationTicket=0L
 private fun context(id: String){if(state.value.farmerContext!=id){farmTicket++;animalListTicket++;animalTicket++;observationTicket++;mutable.update {it.copy(farmerContext=id,farms=LinkRead(),animals=LinkRead(),animal=LinkRead(),animalId=null,observations=LinkRead(),observationAnimalId=null)}}}
 private fun <T> browse(call: suspend ()->T,apply: (LinkRead<T>)->Unit){if(role!=Role.VETERINARIO || !job.isActive)return;scope.launch {
  val value=read(call)
  ensureActive();apply(value)
 }}
 fun readFarms(id: String){if(role!=Role.VETERINARIO || !job.isActive)return;context(id);if(state.value.farms.loading)return;val ticket=++farmTicket;mutable.update {it.copy(farms=it.farms.copy(loading=true,error=null))};browse({repo.farms(id)}){value->if(ticket==farmTicket && state.value.farmerContext==id)mutable.update {it.copy(farms=value.retaining(it.farms))}}}
 fun readAnimals(id: String){if(role!=Role.VETERINARIO || !job.isActive)return;context(id);if(state.value.animals.loading)return;val ticket=++animalListTicket;mutable.update {it.copy(animals=it.animals.copy(loading=true,error=null),animal=LinkRead(),animalId=null)};browse({repo.animals(id)}){value->if(ticket==animalListTicket && state.value.farmerContext==id)mutable.update {it.copy(animals=value.retaining(it.animals))}}}
 fun readAnimal(farmer: String,id: String,invalidate: Boolean=false){if(role!=Role.VETERINARIO || !job.isActive)return;context(farmer);if(!invalidate && state.value.animalId==id && state.value.animal.loading)return;val ticket=++animalTicket;mutable.update {it.copy(animal=LinkRead(loading=true),animalId=id)};browse({repo.animal(farmer,id)}){value->if(ticket==animalTicket && state.value.farmerContext==farmer && state.value.animalId==id)mutable.update {it.copy(animal=value)}}}
 fun clearNotice(){mutable.update {it.copy(error=null,notice=null)}}
 fun consumeNotice(expected: String){mutable.update {if(it.notice==expected)it.copy(notice=null) else it}}
 fun readObservations(farmer: String,id: String){
  if(role!=Role.VETERINARIO || !job.isActive)return
  context(farmer);if(state.value.observationAnimalId==id && state.value.observations.loading)return
  val ticket=++observationTicket
  mutable.update {it.copy(observations=LinkRead(loading=true),observationAnimalId=id)}
  browse({repo.observations(farmer,id)}){value->if(ticket==observationTicket && state.value.farmerContext==farmer && state.value.observationAnimalId==id)mutable.update {it.copy(observations=value)}}
 }
 fun invite(email: String,language: String){
  if(role!=Role.GANADERO || !validVetEmail(email) || state.value.sent!=null)return
  mutate(true){val sent=repo.invite(email,language);currentCoroutineContext().ensureActive();mutable.update {it.copy(sent=sent,notice=if(sent.delivery=="SENT") "sent" else "unconfirmed")}}
 }
 // This explicit acknowledgement permits a conscious new operation; never an automatic retry.
 fun acknowledgeUncertain(){if(!state.value.busy)mutable.update {it.copy(uncertain=false,error=null)}}
 fun newInvite(){if(!state.value.busy)mutable.update {it.copy(sent=null,error=null,notice=null)}}
 fun respond(id: String,accept: Boolean) {
  if (role!=Role.VETERINARIO || id in completedInvitations) return
  mutate(false) {
   repo.respond(id,accept)
   currentCoroutineContext().ensureActive()
   completedInvitations.add(id)
   mutable.update { it.copy(
    notice=if(accept) null else "rejected",
    pending=it.pending.copy(value=it.pending.value?.filterNot { item -> item.id==id }),
   ) }
  }
 }
 fun revoke(id: String){if(role!=Role.GANADERO)return;mutate(false){repo.revoke(id);currentCoroutineContext().ensureActive();mutable.update {it.copy(notice="revoked")}}}
 private fun mutate(invite: Boolean,call: suspend ()->Unit){
  if(!job.isActive || state.value.busy || state.value.uncertain)return
  mutable.update {it.copy(busy=true,error=null,notice=null)}
  scope.launch {
   try {call();ensureActive();refreshAfterMutation()}
   catch(e: CancellationException){throw e}
   catch(e: AuthFailure){ensureActive();mutable.update {it.copy(error=e,uncertain=e.problem in listOf(AuthProblem.NETWORK,AuthProblem.INVALID_RESPONSE) || e.status>=500)};if(!invite) refreshAfterMutation()}
   catch(_: Exception){ensureActive();mutable.update {it.copy(error=AuthFailure(AuthProblem.INVALID_RESPONSE),uncertain=true)}}
   finally {if(job.isActive)mutable.update {it.copy(busy=false)}}
  }
 }
}
