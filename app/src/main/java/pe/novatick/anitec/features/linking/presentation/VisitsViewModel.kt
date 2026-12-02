package pe.novatick.anitec.features.linking.presentation
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import pe.novatick.anitec.features.auth.domain.*
import pe.novatick.anitec.features.linking.domain.*
import pe.novatick.anitec.features.livestock.domain.AnimalSummary
import java.util.TimeZone

data class VisitFormState(val owner:String?=null,val animal:String?=null,val fixed:Boolean=false,
 val farmers:LinkRead<List<LinkedFarmer>> = LinkRead(),val animals:LinkRead<List<AnimalSummary>> = LinkRead(),
 val reason:String="",val date:String="",val time:String="",val attempted:Boolean=false,val busy:Boolean=false,
 val uncertain:Boolean=false,val error:AuthFailure?=null,val confirmed:String?=null,val checked:Boolean=false)
data class VisitRescheduleState(
 val visit: HomeVisit? = null,
 val date: String = "",
 val time: String = "",
 val busy: Boolean = false,
 val uncertain: Boolean = false,
 val error: AuthFailure? = null,
 val confirmed: HomeVisit? = null,
)
data class VisitsState(val day:VisitDay=VisitDay.current(),val agenda:LinkRead<List<HomeVisit>> = LinkRead(),
 val detail:HomeVisit?=null,val detailLoading:Boolean=false,val detailError:AuthFailure?=null,
 val detailVerified: Boolean = false, val form:VisitFormState=VisitFormState(),val revision:Long=0,
 val reschedule: VisitRescheduleState = VisitRescheduleState())
/** Authenticated composition owns this state; cancellation never preserves a previous user's visit data. */
class VisitsViewModel(private val repo:LinkingRepository,private val role:Role,dispatcher:CoroutineDispatcher=Dispatchers.Main.immediate,
 private val now:()->Long=System::currentTimeMillis,private val zone:()->TimeZone=TimeZone::getDefault) {
 private val job=SupervisorJob();private val scope=CoroutineScope(job+dispatcher)
 private val mutable=MutableStateFlow(VisitsState());val state=mutable.asStateFlow()
 private var agendaTicket=0L;private var formTicket=0L;private var animalTicket=0L;private var detailTicket=0L
 fun close(){job.cancel();mutable.value=VisitsState()}
 private fun allowed()=job.isActive && role==Role.VETERINARIO
 private var agendaRequest: Job? = null
 private var detailRequest: Job? = null
 fun focusDay(day:VisitDay){if(allowed()){agendaTicket++;agendaRequest?.cancel();mutable.update{it.copy(day=day,agenda=LinkRead())}}}
 private suspend fun <T> read(call:suspend()->T):LinkRead<T> = try{LinkRead(value=call())}catch(e:CancellationException){throw e}catch(e:AuthFailure){LinkRead(error=e)}catch(_:Exception){LinkRead(error=AuthFailure(AuthProblem.INVALID_RESPONSE))}
 fun load(day:VisitDay=state.value.day){if(!allowed() || (state.value.day==day && state.value.agenda.loading))return;val ticket=++agendaTicket
  val previous=state.value.agenda.takeIf { state.value.day==day } ?: LinkRead()
  agendaRequest?.cancel()
  mutable.update{it.copy(day=day,agenda=previous.copy(loading=true,error=null))};agendaRequest=scope.launch{
  val result=read{repo.todayVisits(day)};ensureActive();if(ticket==agendaTicket)mutable.update{it.copy(agenda=result.retaining(previous))}
 }}
 fun select(visit: HomeVisit) {
  if (!allowed()) return
  detailTicket++
  detailRequest?.cancel()
  detailTarget = null
  mutable.update { it.copy(detail = visit, detailError = null, detailLoading = false, detailVerified = false) }
 }
 private var detailTarget: Pair<String, VisitDay>? = null
 fun loadDetail(id: String, day: VisitDay, invalidate: Boolean = false) {
  if (!allowed() || (!invalidate && detailTarget == (id to day) && state.value.detailLoading)) return
  detailTarget = id to day
  val ticket = ++detailTicket
  detailRequest?.cancel()
  mutable.update { it.copy(detail = null, detailLoading = true, detailError = null, detailVerified = false) }
  detailRequest=scope.launch {
   val result = read { repo.todayVisits(day) }
   ensureActive()
   if (ticket != detailTicket) return@launch
   val item = result.value?.firstOrNull { it.id == id }
   mutable.update {
    it.copy(
     detail = item, detailLoading = false,
     detailError = result.error ?: if (result.value != null && item == null) AuthFailure(AuthProblem.SERVER, 404) else null,
     detailVerified = item != null,
    )
   }
  }
 }
 fun careRecorded(visit: HomeVisit) {
  if (!allowed()) return
  mutable.update { it.copy(revision = it.revision + 1) }
  focusDay(state.value.day)
  load(state.value.day)
  loadDetail(visit.id, VisitDay.current(visit.time), invalidate = true)
 }
 internal fun canReschedule(state: VisitsState = mutable.value, instant: Long = now()): Boolean =
  allowed() && state.detailVerified && state.detail?.let {
   it.displayStatus(instant) == VisitDisplayStatus.OVERDUE && it.hasCareRegistrationContext()
  } == true

 fun beginReschedule() {
  if (canReschedule() && mutable.value.reschedule.visit == null)
   mutable.update { it.copy(reschedule = VisitRescheduleState(visit = it.detail)) }
 }

 fun rescheduleDate(value: String) = editReschedule { it.copy(date = value) }
 fun rescheduleTime(value: String) = editReschedule { it.copy(time = value) }

 private fun editReschedule(change: (VisitRescheduleState) -> VisitRescheduleState) {
  if (!allowed()) return
  mutable.update {
   if (it.reschedule.busy || it.reschedule.uncertain || it.reschedule.confirmed != null) it
   else it.copy(reschedule = change(it.reschedule).copy(error = null))
  }
 }

 fun closeReschedule(): Boolean {
  if (mutable.value.reschedule.busy || mutable.value.reschedule.uncertain) return false
  mutable.update { it.copy(reschedule = VisitRescheduleState()) }
  return true
 }

 fun saveReschedule() {
  val current = mutable.value
  val form = current.reschedule
  val visit = form.visit ?: return
  if (form.busy || form.uncertain || form.confirmed != null || !canReschedule(current) ||
   current.detail?.id != visit.id || current.detail.time != visit.time) return
  val scheduled = visitLocalMillis(form.date, form.time, zone())
  if (scheduled == null || scheduled <= now()) {
   mutable.update { it.copy(reschedule = form.copy(error = AuthFailure(AuthProblem.SERVER, 400, "INVALID_DATE"))) }
   return
  }
  mutable.update { it.copy(reschedule = form.copy(busy = true, error = null)) }
  scope.launch {
   val result = read { repo.rescheduleVisit(visit, scheduled) }
   ensureActive()
   result.value?.let { confirmReschedule(it); return@launch }
   val error = result.error ?: AuthFailure(AuthProblem.INVALID_RESPONSE)
   val uncertain = error.problem in setOf(AuthProblem.NETWORK, AuthProblem.INVALID_RESPONSE) || error.status >= 500
   mutable.update { it.copy(reschedule = form.copy(uncertain = uncertain, error = error)) }
   if (error.status in setOf(403, 404, 409)) {
    load()
    loadDetail(visit.id, VisitDay.current(visit.time, zone()))
   }
  }
 }

 fun checkReschedule() {
  val form = mutable.value.reschedule
  val visit = form.visit ?: return
  if (!allowed() || !form.uncertain || form.busy) return
  val scheduled = visitLocalMillis(form.date, form.time, zone()) ?: return
  mutable.update { it.copy(reschedule = form.copy(busy = true, error = null)) }
  scope.launch {
   val result = read { repo.todayVisits(VisitDay.current(scheduled, zone())) }
   ensureActive()
   val confirmed = result.value?.firstOrNull { it.id == visit.id && it.time == scheduled }
   if (confirmed != null) {
    confirmReschedule(confirmed)
   } else {
    val error = result.error
    mutable.update { it.copy(reschedule = form.copy(
     uncertain = error != null,
     error = error ?: AuthFailure(AuthProblem.SERVER, 409, "INVALID_STATE_TRANSITION"),
    )) }
    if (error == null) {
     load()
     loadDetail(visit.id, VisitDay.current(visit.time, zone()))
    }
   }
  }
 }

 private fun confirmReschedule(visit: HomeVisit) {
  detailTicket++
  detailRequest?.cancel()
  mutable.update { it.copy(
   detail = visit, detailLoading = false, detailError = null, detailVerified = true,
   revision = it.revision + 1, reschedule = VisitRescheduleState(confirmed = visit),
  ) }
  val day=VisitDay.current(visit.time, zone())
  focusDay(day)
  load(day)
 }
 fun begin(owner:String?=null,animal:String?=null){if(!allowed() || state.value.form.busy || state.value.form.uncertain ||
  (state.value.form.owner==owner && state.value.form.animal==animal && state.value.form.farmers.loading))return
  val ticket=++formTicket;animalTicket++;mutable.update{it.copy(form=VisitFormState(owner=owner,animal=animal,fixed=owner!=null && animal!=null,farmers=LinkRead(loading=true)))}
  scope.launch{val result=read{repo.farmers()};ensureActive();if(ticket==formTicket){mutable.update{it.copy(form=it.form.copy(farmers=result))};if(owner!=null)chooseOwner(owner,animal)}}
 }
 fun chooseOwner(owner:String,selectedAnimal:String?=null){if(!allowed() || state.value.form.busy || state.value.form.uncertain)return
  val current=state.value.form;if(current.farmers.value?.none{it.id==owner}!=false || (current.owner==owner && current.animals.loading))return
  val form=formTicket;val ticket=++animalTicket
  mutable.update{it.copy(form=it.form.copy(owner=owner,animal=selectedAnimal,animals=LinkRead(loading=true),error=null))}
  scope.launch{val result=read{repo.animals(owner).content};ensureActive();if(form==formTicket && ticket==animalTicket)mutable.update{
   val chosen=if(current.fixed)selectedAnimal else selectedAnimal?.takeIf{id->result.value?.any{a->a.id==id}==true}
   it.copy(form=it.form.copy(animals=result,animal=chosen))
  }}
 }
 fun chooseAnimal(id:String){edit{if(it.animals.value?.any{a->a.id==id}==true)it.copy(animal=id) else it}}
 private fun edit(change:(VisitFormState)->VisitFormState){if(allowed())mutable.update{if(it.form.busy || it.form.uncertain)it else it.copy(form=change(it.form).copy(error=null,confirmed=null))}}
 fun reason(value:String)=edit{it.copy(reason=value)}
 fun date(value:String)=edit{it.copy(date=value)}
 fun time(value:String)=edit{it.copy(time=value)}
 fun canSave(f:VisitFormState=state.value.form)=visitInputValid(f.owner,f.animal,f.reason,f.date,f.time,now(),zone()) && f.animals.value?.any{it.id==f.animal}==true
 fun save(){if(!allowed())return;val f=state.value.form;if(f.busy || f.uncertain || f.confirmed!=null)return
  mutable.update{it.copy(form=it.form.copy(attempted=true))};if(!canSave(f))return
  val form=formTicket;val millis=visitLocalMillis(f.date,f.time,zone())!!;val utc=VisitDay.current(millis,zone()).utc(millis)
  mutable.update{it.copy(form=it.form.copy(busy=true,error=null))};scope.launch{
   try{val id=repo.scheduleVisit(f.owner!!,f.animal!!,utc,f.reason);ensureActive();if(form==formTicket){mutable.update{it.copy(form=it.form.copy(busy=false,confirmed=id),revision=it.revision+1)};load(VisitDay.current(millis,zone()))}}
   catch(e:CancellationException){throw e}
   catch(e:Exception){ensureActive();val error=e as? AuthFailure ?: AuthFailure(AuthProblem.INVALID_RESPONSE);if(form==formTicket)mutable.update{
    it.copy(form=it.form.copy(busy=false,error=error,uncertain=error.problem in listOf(AuthProblem.NETWORK,AuthProblem.INVALID_RESPONSE) || error.status>=500,checked=false))
   }}
  }
 }
 fun checkUncertain(){val f=state.value.form;if(!f.uncertain || f.busy || !allowed())return;val millis=visitLocalMillis(f.date,f.time,zone()) ?: return
  mutable.update{it.copy(form=it.form.copy(busy=true,checked=false))};val ticket=formTicket
  scope.launch{val result=read{repo.todayVisits(VisitDay.current(millis,zone()))};ensureActive();if(ticket==formTicket)mutable.update{
   it.copy(day=VisitDay.current(millis,zone()),agenda=result,form=it.form.copy(busy=false,checked=result.value!=null && result.error==null))
  }}
 }
 fun acknowledgeUncertain(){if(allowed() && state.value.form.checked && !state.value.form.busy)mutable.update{it.copy(form=it.form.copy(uncertain=false,error=null,checked=false))}}
 fun dismiss():Boolean{if(state.value.form.busy || state.value.form.uncertain)return false;formTicket++;animalTicket++;mutable.update{it.copy(form=VisitFormState())};return true}
}
