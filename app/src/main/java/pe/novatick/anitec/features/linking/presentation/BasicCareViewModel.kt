package pe.novatick.anitec.features.linking.presentation
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import pe.novatick.anitec.features.auth.domain.*
import pe.novatick.anitec.features.linking.domain.HomeVisit
import pe.novatick.anitec.features.linking.domain.LinkedFarmer
import pe.novatick.anitec.features.linking.domain.LinkingRepository
import pe.novatick.anitec.features.livestock.domain.*

data class BasicCareState(val animalId:String="",val farmerId:String="",val title:String="",val description:String="",val date:String="",
 val attempted:Boolean=false,val busy:Boolean=false,val uncertain:Boolean=false,val error:AuthFailure?=null,val saved:BasicCare?=null,
 val detail:BasicCare?=null,val reading:Boolean=false,val readError:AuthFailure?=null,val readTarget:Pair<String,String>?=null,
 val draft: ClinicalDraft = ClinicalDraft(),
 val validationAttempt: Int = 0,
 val visitId: String? = null,
)
data class CareSelection(
 val farmers: LinkRead<List<LinkedFarmer>> = LinkRead(),
 val inventory: LinkRead<Inventory> = LinkRead(),
)

internal data class CareItemsState(
 val target: Pair<String, String>? = null,
 val result: LinkRead<List<CareItem>> = LinkRead(),
 val canAdd: Boolean = false,
 val adding: Boolean = false,
 val uncertain: Boolean = false,
 val addError: AuthFailure? = null,
)

class BasicCareViewModel(
 private val repo: LinkingRepository,
 private val role: Role,
 dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
 private val profileId: String? = null,
 private val now: () -> Long = System::currentTimeMillis,
 private val maxDateAt: (Long) -> String = { clinicalDateLimit(it) },
) {
 val clinicalWritesEnabled: Boolean get() = role == Role.VETERINARIO && repo.clinicalWritesEnabled
 internal val farmerReadOnly: Boolean get() = role == Role.GANADERO
 internal fun maxDate(): String = maxDateAt(now())
 internal fun today(): String = civilDateAt(now())
 internal fun canEditAttention(detail: BasicCare): Boolean =
  clinicalWritesEnabled && detail.version != null && detail.veterinarianId == profileId
 private var editTarget: BasicCare? = null

 private val careItemsState = MutableStateFlow(CareItemsState())
 internal val careItems = careItemsState.asStateFlow()
 private var itemsRequest: Job? = null
 private val uncertainItems = mutableSetOf<String>()

 internal fun readCareItems(animalId: String, attentionId: String) {
  if (!job.isActive || careItemsState.value.adding) return
  val target = animalId to attentionId
  if (careItemsState.value.target == target && itemsRequest?.isActive == true) return
  itemsRequest?.cancel()
  val uncertain = attentionId in uncertainItems
  careItemsState.value = CareItemsState(target, LinkRead(loading = true), uncertain = uncertain)
  itemsRequest = scope.launch {
   var canAdd = false
   val result = readSelection {
    val detail = repo.care(attentionId, animalId)
    if (detail.version == null) throw AuthFailure(AuthProblem.SERVER, 404)
    canAdd = clinicalWritesEnabled && profileId == detail.veterinarianId
    repo.careItems(attentionId)
   }
   ensureActive()
   careItemsState.value = CareItemsState(target, result, canAdd && result.value != null, uncertain = uncertain)
  }
 }

 internal fun addCareItem(content: String) {
  val current = careItemsState.value
  val (animalId, attentionId) = current.target ?: return
  if (!job.isActive || !current.canAdd || current.adding || current.uncertain || !careItemValid(content)) return
  careItemsState.value = current.copy(adding = true, addError = null)
  scope.launch {
   val result = readSelection { repo.addCareItem(attentionId, animalId, content) }
   ensureActive()
   val error = result.error
   if (error == null) {
    careItemsState.update { it.copy(adding = false) }
    readCareItems(animalId, attentionId)
   } else {
    val uncertain = error.isUncertainWrite()
    if (uncertain) uncertainItems.add(attentionId)
    val accessLost = error.status in setOf(401, 403, 404) ||
     error.problem in setOf(AuthProblem.UNAUTHORIZED, AuthProblem.FORBIDDEN, AuthProblem.RELOGIN)
    careItemsState.update {
     it.copy(
      adding = false, uncertain = uncertain, canAdd = !accessLost,
      result = if (accessLost) LinkRead(error = error) else it.result, addError = error,
     )
    }
   }
  }
 }

 private fun AuthFailure.isUncertainWrite(): Boolean =
  problem in setOf(AuthProblem.NETWORK, AuthProblem.INVALID_RESPONSE) || status >= 500

 data class History(val animalId: String? = null, val result: LinkRead<List<CareSummary>> = LinkRead())

 private val historyState = MutableStateFlow(History())
 val history = historyState.asStateFlow()
 private var historyRequest: Job? = null
 private var detailRequest: Job? = null

 fun readHistory(animalId: String) {
  if (!job.isActive || (historyState.value.animalId == animalId && historyRequest?.isActive == true)) return
  historyRequest?.cancel()
  historyState.value = History(animalId, LinkRead(loading = true))
  historyRequest = scope.launch {
   val result = try {
    LinkRead(value = repo.medicalHistory(animalId))
   } catch (e: CancellationException) {
    throw e
   } catch (e: Exception) {
    LinkRead(error = e as? AuthFailure ?: AuthFailure(AuthProblem.INVALID_RESPONSE))
   }
   ensureActive()
   historyState.value = History(animalId, result)
  }
 }

 private val job=SupervisorJob();private val scope=CoroutineScope(job+dispatcher);private var formTicket=0L;private var readTicket=0L
 private val mutable=MutableStateFlow(BasicCareState());val state=mutable.asStateFlow()
 private val selectionState = MutableStateFlow(CareSelection())
 val selection = selectionState.asStateFlow()
 private var farmersRequest: Job? = null
 private var animalsRequest: Job? = null
 private var selectingTarget = false

 fun close() {
  job.cancel()
  mutable.value = BasicCareState()
  historyState.value = History()
  selectionState.value = CareSelection()
  careItemsState.value = CareItemsState()
  uncertainItems.clear()
 }

 fun begin(farmer: String, animal: String, visit: HomeVisit? = null, editing: BasicCare? = null) {
  if (!canEditForm() || (editing != null && (!canEditAttention(editing) || editing.animalId != animal))) return
  editTarget = editing
  formTicket++
  farmersRequest?.cancel()
  animalsRequest?.cancel()
  selectionState.value = CareSelection()
  selectingTarget = farmer.isEmpty() && animal.isEmpty()
  val openedAt = now()
  mutable.value = BasicCareState(
   animalId = animal, farmerId = farmer, visitId = visit?.id,
   title = editing?.title ?: visit?.reason?.takeIf { careTitleIssue(it) == null }.orEmpty(),
   description = editing?.description.orEmpty(),
   date = editing?.date ?: minOf(civilDateAt(openedAt), maxDateAt(openedAt)),
  )
  if (selectingTarget) loadFarmers()
 }

 private fun canEditForm(): Boolean {
  val current = state.value
  return job.isActive && !current.busy && !current.uncertain && current.saved == null
 }

 fun loadFarmers() {
  if (role != Role.VETERINARIO || !selectingTarget || !canEditForm() || farmersRequest?.isActive == true) return
  farmersRequest?.cancel()
  selectionState.update { it.copy(farmers = LinkRead(loading = true)) }
  farmersRequest = scope.launch {
   val result = readSelection { repo.farmers() }
   ensureActive()
   selectionState.update { it.copy(farmers = result) }
  }
 }

 fun chooseFarmer(id: String) {
  if (!selectingTarget || !canEditForm() ||
      selection.value.farmers.value?.any { it.id == id } != true) return
  if (state.value.farmerId == id &&
      (selection.value.inventory.loading || selection.value.inventory.value != null)) return
  animalsRequest?.cancel()
  mutable.update { it.copy(farmerId = id, animalId = "", error = null) }
  selectionState.update { it.copy(inventory = LinkRead(loading = true)) }
  animalsRequest = scope.launch {
   val result = readSelection { repo.animals(id) }
   ensureActive()
   if (state.value.farmerId == id) selectionState.update { it.copy(inventory = result) }
  }
 }

 fun chooseAnimal(id: String) {
  if (!selectingTarget || !canEditForm()) return
  val owner = state.value.farmerId
  if (selection.value.inventory.value?.content?.any { it.id == id && it.ownerId == owner } == true) {
   mutable.update { it.copy(animalId = id, error = null) }
  }
 }

 private suspend fun <T> readSelection(read: suspend () -> T): LinkRead<T> = try {
  LinkRead(value = read())
 } catch (e: CancellationException) {
  throw e
 } catch (e: Exception) {
  LinkRead(error = e as? AuthFailure ?: AuthFailure(AuthProblem.INVALID_RESPONSE))
 }
 private fun edit(change:(BasicCareState)->BasicCareState){if(job.isActive && !state.value.busy && !state.value.uncertain)mutable.update{change(it).copy(error=null)}}
 fun title(value:String)=edit{it.copy(title=value)};fun description(value:String)=edit{it.copy(description=value)};fun date(value:String)=edit{it.copy(date=value)}
 internal fun treatment(index: Int?, value: CareTreatment): Boolean =
  value.isValid(maxDate()) && updateDraft { it.copy(treatments = it.treatments.withEntry(index, value)) }

 internal fun vaccination(index: Int?, value: CareVaccination): Boolean =
  value.isValid(maxDate()) && updateDraft { it.copy(vaccinations = it.vaccinations.withEntry(index, value)) }

 internal fun draftCareItem(index: Int?, value: String): Boolean =
  careItemValid(value) && (index != null || state.value.draft.careItems.size < MAX_CARE_ITEMS) &&
   updateDraft { it.copy(careItems = it.careItems.withEntry(index, value)) }

 internal fun removeTreatment(index: Int) { updateDraft { it.copy(treatments = it.treatments.withoutEntry(index)) } }

 internal fun removeVaccination(index: Int) { updateDraft { it.copy(vaccinations = it.vaccinations.withoutEntry(index)) } }

 internal fun removeCareItem(index: Int) { updateDraft { it.copy(careItems = it.careItems.withoutEntry(index)) } }

 private fun updateDraft(change: (ClinicalDraft) -> ClinicalDraft): Boolean {
  if (!clinicalWritesEnabled || !canEditForm()) return false
  mutable.update { it.copy(draft = change(it.draft), error = null) }
  return true
 }

 private fun <T> List<T>.withEntry(index: Int?, value: T): List<T> = when (index) {
  null -> this + value
  in indices -> toMutableList().apply { set(index, value) }
  else -> this
 }

 private fun <T> List<T>.withoutEntry(index: Int): List<T> = filterIndexed { position, _ -> position != index }

 fun save() {
  val s = state.value
  if (!canEditForm() || s.error?.code in setOf("ATTENTION_ALREADY_EXISTS", "ATTENTION_VERSION_CONFLICT")) return
  mutable.update { it.copy(attempted = true, validationAttempt = it.validationAttempt + 1, error = null) }
  if (role != Role.VETERINARIO) {
   mutable.update { it.copy(error = AuthFailure(AuthProblem.FORBIDDEN, 403)) }
   return
  }
  if (selectingTarget &&
      selection.value.inventory.value?.content?.any { it.id == s.animalId && it.ownerId == s.farmerId } != true) return
  val input = NewBasicCare(s.animalId, s.title, s.description, s.date, s.draft, s.visitId)
  val maxDate = maxDate()
  if (!careInputValid(input, maxDate) || !s.draft.isValid(maxDate)) return
  val ticket = formTicket
  val editing = editTarget
  mutable.update { it.copy(busy = true) }
  scope.launch {
   try {
    val result = if (editing == null) repo.createCare(s.farmerId, input) else repo.editCare(editing, input)
    ensureActive()
    if (ticket == formTicket) mutable.update { it.copy(busy = false, saved = result) }
   } catch (e: CancellationException) {
    throw e
   } catch (e: Exception) {
    ensureActive()
    if (ticket == formTicket) {
     val error = e as? AuthFailure ?: AuthFailure(AuthProblem.INVALID_RESPONSE)
     mutable.update {
      it.copy(busy = false, error = error, uncertain = error.isUncertainWrite(),
       validationAttempt = if (error.status == 400) it.validationAttempt + 1 else it.validationAttempt)
     }
    }
   }
  }
 }
 fun consumeSaved() {
  if (mutable.value.saved != null) {
   historyRequest?.cancel()
   historyState.value = History()
  }
  mutable.update { it.copy(saved = null) }
 }
 fun read(id:String,animal:String){if(!job.isActive || (state.value.readTarget==(animal to id) && detailRequest?.isActive==true))return;val ticket=++readTicket;detailRequest?.cancel();mutable.update{it.copy(detail=null,reading=true,readError=null,readTarget=animal to id)};detailRequest=scope.launch{
  try{val result=repo.care(id,animal);ensureActive();if(ticket==readTicket)mutable.update{it.copy(detail=result,reading=false)}}
  catch(e:CancellationException){throw e}catch(e:Exception){ensureActive();if(ticket==readTicket)mutable.update{it.copy(reading=false,readError=e as? AuthFailure ?: AuthFailure(AuthProblem.INVALID_RESPONSE))}}
 }}
}
