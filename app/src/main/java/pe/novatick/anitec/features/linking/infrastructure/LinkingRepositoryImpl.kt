package pe.novatick.anitec.features.linking.infrastructure
import kotlinx.coroutines.CancellationException
import pe.novatick.anitec.BuildConfig
import pe.novatick.anitec.core.network.AuthorizedRequests
import pe.novatick.anitec.features.auth.domain.*
import pe.novatick.anitec.features.linking.domain.*
import retrofit2.Response
import pe.novatick.anitec.features.livestock.domain.*
import pe.novatick.anitec.features.livestock.infrastructure.LivestockApi
import java.util.UUID
import java.text.SimpleDateFormat
import java.text.ParsePosition
import java.util.Locale

class LinkingRepositoryImpl(private val api: LinkingApi,private val requests: AuthorizedRequests,private val livestock: LivestockApi?=null,
 override val clinicalWritesEnabled: Boolean = BuildConfig.API_ENVIRONMENT == "LAB",
 private val profile: ()->Profile?) : LinkingRepository {
 private fun invalid(): Nothing=throw AuthFailure(AuthProblem.INVALID_RESPONSE)
 private fun id(s: String?): String=s?.takeIf {runCatching {UUID.fromString(it).toString()==it.lowercase()}.getOrDefault(false)} ?: invalid()
 private fun text(s: String?)=s?.takeIf(String::isNotBlank) ?: invalid()
 private fun count(n: Long?)=n?.takeIf {it>=0} ?: invalid()
 private fun date(s: String?,civil: Boolean=false): String=text(s).also {
  val raw=if(civil) it else it.replace(Regex("\\.\\d+Z$"),"Z")
  val parser=SimpleDateFormat(if(civil) "yyyy-MM-dd" else "yyyy-MM-dd'T'HH:mm:ss'Z'",Locale.US).apply {isLenient=false}
  val pos=ParsePosition(0);if(parser.parse(raw,pos)==null || pos.index!=raw.length) invalid()
 }
 private fun role(expected: Role): Profile=(profile() ?: throw AuthFailure(AuthProblem.RELOGIN)).also {if(it.role!=expected) throw AuthFailure(AuthProblem.FORBIDDEN,403)}
 private suspend fun <T> mapped(block: suspend ()->T): T=try {block()} catch(e: CancellationException){throw e} catch(e: AuthFailure){throw e} catch(_: Exception){invalid()}
 private fun <T> expected(r: Response<T>,code: Int=200)=r.also {if(it.isSuccessful && it.code()!=code) invalid()}
 private fun civilDate(value: String?): String = text(value).also { if (!validCareDate(it)) invalid() }
 private fun basicCare(d:BasicCareDto, includeClinical: Boolean = false):BasicCare {

  return BasicCare(
   id(d.id), id(d.animalId), text(d.title), text(d.description), civilDate(d.attentionDate),
   id(d.veterinarianId), text(d.vetName),
   treatments = if (includeClinical) d.treatments.orEmpty().map {
    CareTreatment(text(it.description), civilDate(it.date), it.name?.takeIf(String::isNotBlank))
   } else emptyList(),
   vaccinations = if (includeClinical) d.vaccinations.orEmpty().map {
    CareVaccination(text(it.name), civilDate(it.date), it.observations?.takeIf(String::isNotBlank))
   } else emptyList(),
   instructions = if (includeClinical) d.instructions?.let {
    CareInstructions(text(it.content), it.authorName?.takeIf(String::isNotBlank), it.updatedAt)
   } else null,
   version = d.version?.let(::count),
  )
 }
 override suspend fun care(id:String,animalId:String)=mapped {
  val target = this.id(animalId)
  val me=profile() ?: throw AuthFailure(AuthProblem.RELOGIN)
  val result=basicCare(requests.execute{expected(api.care(it,this.id(id)))}, includeClinical = true)
  if(result.id!=id || result.animalId!=target)invalid()
  val current = profile()
  if (current?.id != me.id || current.role != me.role) throw AuthFailure(AuthProblem.RELOGIN)
  result
 }
 override suspend fun medicalHistory(animalId: String): List<CareSummary> = mapped {
  val me = profile() ?: throw AuthFailure(AuthProblem.RELOGIN)
  val target = id(animalId)
  val rows = requests.execute { expected(api.medicalHistory(it, target)) }.map { dto ->
   val care = basicCare(dto)
   if (care.animalId != target) invalid()
   CareSummary(care.id, care.title, care.vetName, care.date, care.description)
  }
  if (rows.distinctBy { it.id }.size != rows.size) invalid()
  val current = profile()
  if (current?.id != me.id || current.role != me.role) throw AuthFailure(AuthProblem.RELOGIN)
  rows.sortedWith(careSummaryOrder)
 }
 override suspend fun createCare(farmerId: String, input: NewBasicCare) = mapped {
  val me = role(Role.VETERINARIO)
  val draft = input.draft
  val maxDate = clinicalDateLimit()
  if (!careInputValid(input, maxDate) || !draft.isValid(maxDate)) throw AuthFailure(AuthProblem.SERVER, 400, "VALIDATION_ERROR")
  if ((!draft.isEmpty || input.visitId != null) && !clinicalWritesEnabled) throw AuthFailure(AuthProblem.FORBIDDEN, 403)
  animal(farmerId, input.animalId)
  checkClinicalIdentity(me)
  val treatments = draft.treatments.map { TreatmentRequest(it.name!!.trim(), it.description.trim(), it.date) }
  val vaccines = draft.vaccinations.map {
   VaccinationRequest(it.name.trim(), it.date, it.observations?.trim()?.takeIf(String::isNotEmpty))
  }
  val request = BasicCareRequest(
   input.animalId, input.title, input.description, input.date,
   treatments.takeIf(List<*>::isNotEmpty), vaccines.takeIf(List<*>::isNotEmpty),
   draft.careItems.map { CareItemRequest(it.trim()) }.takeIf(List<*>::isNotEmpty),
   visitId = input.visitId?.let(::id),
  )
  val result = basicCare(requests.execute { expected(api.createCare(it, request), 201) }, includeClinical = !draft.isEmpty)
  checkClinicalIdentity(me)
  if (result.animalId != input.animalId || result.veterinarianId != me.id || result.title != input.title.trim() ||
      result.description != input.description || result.date != input.date) invalid()
  if (!draft.isEmpty && (result.version == null ||
      result.treatments.groupingBy { it }.eachCount() !=
      treatments.map { CareTreatment(it.description, it.appliedDate, it.name) }.groupingBy { it }.eachCount() ||
      result.vaccinations.groupingBy { it }.eachCount() !=
      vaccines.map { CareVaccination(it.name, it.appliedDate, it.observations) }.groupingBy { it }.eachCount())) invalid()
  result
 }

 override suspend fun editCare(original: BasicCare, input: NewBasicCare): BasicCare = mapped {
  val me = role(Role.VETERINARIO)
  val version = original.version
  if (!clinicalWritesEnabled || version == null || original.veterinarianId != me.id) throw AuthFailure(AuthProblem.FORBIDDEN, 403)
  if (original.animalId != input.animalId || !input.draft.isEmpty || input.visitId != null || !careInputValid(input)) {
   throw AuthFailure(AuthProblem.SERVER, 400, "VALIDATION_ERROR")
  }
  val latest = care(original.id, original.animalId)
  if (latest.veterinarianId != me.id) throw AuthFailure(AuthProblem.FORBIDDEN, 403)
  if (latest.version != version) throw AuthFailure(AuthProblem.SERVER, 409, "ATTENTION_VERSION_CONFLICT")
  checkClinicalIdentity(me)
  val payload = CareEditRequest(version, input.title, input.description, input.date)
  val updated = basicCare(requests.execute { expected(api.editCare(it, latest.id, payload)) }, includeClinical = true)
  checkClinicalIdentity(me)
  if (updated.id != latest.id || updated.animalId != latest.animalId || updated.veterinarianId != me.id ||
      updated.version != version + 1 || updated.title != input.title.trim() ||
      updated.description != input.description || updated.date != input.date) invalid()
  updated
 }

 override suspend fun careItems(attentionId: String): List<CareItem> = mapped {
  val me = profile() ?: throw AuthFailure(AuthProblem.RELOGIN)
  val target = id(attentionId)
  val items = requests.execute { expected(api.careItems(it, target)) }.map { careItem(it, target) }
  checkClinicalIdentity(me)
  if (items.distinctBy { it.id }.size != items.size) invalid()
  items
 }

 override suspend fun addCareItem(attentionId: String, animalId: String, content: String): CareItem = mapped {
  val me = role(Role.VETERINARIO)
  if (!clinicalWritesEnabled) throw AuthFailure(AuthProblem.FORBIDDEN, 403)
  if (!careItemValid(content)) throw AuthFailure(AuthProblem.SERVER, 400, "VALIDATION_ERROR")
  val attention = care(attentionId, animalId)
  if (attention.version == null || attention.veterinarianId != me.id) throw AuthFailure(AuthProblem.FORBIDDEN, 403)
  checkClinicalIdentity(me)
  val request = CareItemRequest(content.trim())
  val item = careItem(requests.execute { expected(api.addCareItem(it, attention.id, request), 201) }, attention.id)
  checkClinicalIdentity(me)
  if (item.authorId != me.id || item.content != request.content || item.source != CareItemSource.INDEPENDENT) invalid()
  item
 }

 private fun careItem(dto: CareItemDto, attentionId: String): CareItem = CareItem(
  id(dto.id), id(dto.attentionId).also { if (it != attentionId) invalid() }, text(dto.content),
  id(dto.authorId), dto.authorName?.takeIf(String::isNotBlank), date(dto.createdAt),
  CareItemSource.entries.firstOrNull { it.name == dto.source } ?: invalid(),
 )

 override val recentCareEnabled: Boolean get() = clinicalWritesEnabled

 override suspend fun recentCare(page: Int, size: Int): RecentCarePage = mapped {
  val me = role(Role.GANADERO)
  if (!recentCareEnabled) throw AuthFailure(AuthProblem.FORBIDDEN, 403)
  val response = requests.execute { expected(api.recentCare(it, page, size)) }
  checkClinicalIdentity(me)
  val rows = response.content ?: invalid()
  val hasNext = response.hasNext ?: invalid()
  if (response.page != page || response.size != size || rows.size > size || (hasNext && rows.size != size)) invalid()
  val entries = rows.map {
   id(it.veterinarianId)
   date(it.careCreatedAt)
   RecentCare(id(it.animalId), it.animalName,
    CareSummary(id(it.attentionId), text(it.title), text(it.vetName), civilDate(it.attentionDate), text(it.summary)))
  }
  if (entries.distinctBy { it.summary.id }.size != entries.size) invalid()
  RecentCarePage(entries, hasNext)
 }

 private fun checkClinicalIdentity(me: Profile) {
  val current = profile()
  if (current?.id != me.id || current.role != me.role) throw AuthFailure(AuthProblem.RELOGIN)
 }
 private fun invitation(d: InvitationDto,expectedStatus: String)=Invitation(id(d.invitationId),text(d.vetEmail),text(d.status).also {if(it!=expectedStatus) invalid()},text(d.emailDelivery).also {if(it !in listOf("SENT","UNCONFIRMED")) invalid()},date(d.sentAt))
 override suspend fun links()=mapped {
  val me=profile() ?: throw AuthFailure(AuthProblem.RELOGIN)
  val d=requests.execute {expected(api.links(it))};val list=d.links ?: invalid()
  if(count(d.activeLinksCount)!=list.size.toLong()) invalid()
  list.map {if(it.status!="ACTIVA") invalid();val farmer=id(it.farmerId);val vet=id(it.vetId)
   if((me.role==Role.GANADERO && farmer!=me.id)||(me.role==Role.VETERINARIO && vet!=me.id)) invalid()
   VetLink(id(it.linkId),farmer,text(it.farmerName),vet,text(it.vetName),date(it.linkedAt))
  }.also {if(it.map {v->v.id}.distinct().size!=it.size) invalid()}
 }
 override suspend fun invite(email: String,language: String)=mapped {
  role(Role.GANADERO);if(!validVetEmail(email)) throw AuthFailure(AuthProblem.SERVER,400,"VALIDATION_ERROR")
  invitation(requests.execute {expected(api.invite(it,if(language=="en") "en" else "es",InviteRequest(email.trim())),201)},"PENDIENTE")
 }
 override suspend fun pending()=mapped {
  role(Role.VETERINARIO);requests.execute {expected(api.pending(it))}.map {PendingInvitation(id(it.invitationId),text(it.farmerName),date(it.sentDate,true))}
   .also {if(it.map {v->v.id}.distinct().size!=it.size) invalid()}
 }
 override suspend fun respond(id: String,accept: Boolean)=mapped {
  role(Role.VETERINARIO);val target=this.id(id)
  invitation(requests.execute {expected(api.respond(it,target,RespondRequest(if(accept) "ACCEPT" else "REJECT")))},if(accept) "ACEPTADA" else "RECHAZADA").also {if(it.id!=target) invalid()}
 }
 override suspend fun farmers()=mapped {
  role(Role.VETERINARIO);val d=requests.execute {expected(api.farmers(it))};val list=d.farmers ?: invalid()
  if(count(d.activeLinksCount)!=list.size.toLong()) invalid()
  list.map {LinkedFarmer(id(it.farmerId),text(it.farmerName),count(it.animalsCount),(it.farms ?: invalid()).map {f->LinkedFarm(id(f.farmId),text(f.farmName),count(f.animalsCount))})}
   .also {if(it.map {f->f.id}.distinct().size!=it.size) invalid()}
 }
 override suspend fun capacity()=mapped {
  val me=role(Role.VETERINARIO);val d=requests.execute {expected(api.capacity(it))}
  LinkCapacity(id(d.vetId).also {if(it!=me.id) invalid()},d.allowedRanchers?.takeIf {it>=0} ?: invalid(),d.activeLinks?.takeIf {it>=0} ?: invalid(),count(d.lastPlanRevision))
 }
 override suspend fun revoke(id: String)=mapped {
  role(Role.GANADERO);val target=this.id(id);val d=requests.execute {expected(api.revoke(it,target))}
  if(this.id(d.linkId)!=target || d.status!="REVOCADA") invalid();date(d.revokedAt);Unit
 }
 override suspend fun todayVisits(day: VisitDay)=mapped {
  role(Role.VETERINARIO)
  val result=requests.execute {expected(api.visits(it,day.utc(day.start),day.utc(day.end)))}.map {d->
   id(d.animalId);id(d.farmerId)
   if(d.type !in listOf("VISITA","CONTROL") || d.status !in listOf("PROGRAMADA","COMPLETADA","CANCELADA"))invalid()
   if(d.attentionId != null && d.status != "COMPLETADA")invalid()
   HomeVisit(id(d.id),d.animalName,text(d.farmerName),visitInstant(d.scheduledAt),d.status!!,d.reason,id(d.animalId),id(d.farmerId),d.type!!,d.attentionId?.let(::id))
  }
  if(result.map {it.id}.distinct().size!=result.size)invalid()
  result.filter {day.contains(it.time)}.sortedBy {it.time}
 }
 override suspend fun upcomingVisits()=mapped {
  val me=role(Role.GANADERO)
  val result=requests.execute{expected(api.upcomingVisits(it))}.map{d->
   val time = visitInstant(d.scheduledAt)
   if(d.status!="PROGRAMADA" || d.type !in listOf("VISITA","CONTROL"))invalid()
   FarmerVisit(HomeVisit(id(d.id),text(d.animalName),text(d.farmerName),time,d.status!!,d.reason,id(d.animalId),me.id,d.type!!),text(d.animalCode),text(d.vetName))
  }
  if(profile()?.id!=me.id || profile()?.role!=Role.GANADERO)throw AuthFailure(AuthProblem.RELOGIN)
  if(result.map{it.visit.id}.distinct().size!=result.size)invalid()
  result.sortedWith(compareBy<FarmerVisit>{it.visit.time}.thenBy{it.visit.id})
 }
 private fun visitInstant(value: String?): Long {
   val stamp=text(value)
   if(!stamp.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(?:\\.[0-9]{1,9})?Z")))invalid()
   val base=stamp.replace(Regex("\\.\\d+Z$"),"Z")
   return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'",Locale.US).apply{timeZone=java.util.TimeZone.getTimeZone("UTC");isLenient=false}.parse(base)!!.time+
    (Regex("\\.(\\d+)Z$").find(stamp)?.groupValues?.get(1)?.take(3)?.padEnd(3,'0')?.toLong() ?: 0L)
 }
 override suspend fun scheduleVisit(farmerId:String,animalId:String,scheduledAt:String,reason:String)=mapped {
  role(Role.VETERINARIO)
  if(reason.isBlank() || reason.length>255)throw AuthFailure(AuthProblem.SERVER,400,"VALIDATION_ERROR")
  val raw=date(scheduledAt)
  val parser=SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'",Locale.US).apply{timeZone=java.util.TimeZone.getTimeZone("UTC")}
  if(parser.parse(raw)!!.time<=System.currentTimeMillis())throw AuthFailure(AuthProblem.SERVER,400,"INVALID_DATE")
  animal(farmerId,animalId) // Fresh linked-owner and animal authorization before the single POST.
  val d=requests.execute{expected(api.scheduleVisit(it,ScheduleVisitRequest(id(animalId),scheduledAt,reason)),201)}
  if(id(d.animalId)!=animalId || id(d.farmerId)!=farmerId || d.type!="VISITA" || d.status!="PROGRAMADA" || date(d.scheduledAt)!=scheduledAt || d.reason!=reason)invalid()
  id(d.id)
 }
 override suspend fun rescheduleVisit(visit: HomeVisit, scheduledAt: Long): HomeVisit = mapped {
  val me = role(Role.VETERINARIO)
  val now = System.currentTimeMillis()
  val target = id(visit.id)
  if (visit.displayStatus(now) != VisitDisplayStatus.OVERDUE || !visit.hasCareRegistrationContext())
   throw AuthFailure(AuthProblem.SERVER, 409, "INVALID_STATE_TRANSITION")
  if (scheduledAt <= now || scheduledAt % 1000L != 0L)
   throw AuthFailure(AuthProblem.SERVER, 400, "INVALID_DATE")
  val request = RescheduleVisitRequest(VisitDay.current(scheduledAt).utc(scheduledAt))
  val result = requests.execute { expected(api.rescheduleVisit(it, target, request)) }
  val current = profile()
  if (current?.id != me.id || current.role != me.role) throw AuthFailure(AuthProblem.RELOGIN)
  if (id(result.id) != target || id(result.animalId) != visit.animalId || id(result.farmerId) != visit.farmerId ||
   result.type != visit.type || result.reason != visit.reason || result.status != "PROGRAMADA" ||
   visitInstant(result.scheduledAt) != scheduledAt) invalid()
  visit.copy(time = scheduledAt)
 }
 override suspend fun observations(farmerId: String,animalId: String)=mapped {
  animal(farmerId,animalId) // Fresh link and selected-farmer animal scope before reading history.
  val wire=livestock ?: invalid()
  requests.execute {expected(wire.observations(it,id(animalId)))}.map {d->
   AnimalObservation(id(d.id),text(d.text),d.authorName?.takeIf(String::isNotBlank),d.date?.let {date(it,true)})
  }.also {if(it.map {o->o.id}.distinct().size!=it.size) invalid()}
 }
 // Reuse Livestock wire DTOs, but keep veterinarian scope separate from the owner's mutation repository.
 private suspend fun allowedFarmer(farmerId: String): LinkedFarmer {
  role(Role.VETERINARIO);val target=id(farmerId)
  return farmers().firstOrNull {it.id==target} ?: throw AuthFailure(AuthProblem.FORBIDDEN,403)
 }
 override suspend fun farms(farmerId: String)=mapped {
  val owner=allowedFarmer(farmerId);val wire=livestock ?: invalid()
  val result=requests.execute {expected(wire.farms(it))}.onEach {id(it.ownerId);id(it.id)}.filter {it.ownerId==owner.id}.map {
   val farm=id(it.id);if(owner.farms.none {f->f.id==farm}) invalid()
   Farm(farm,text(it.name),it.location,owner.id,date(it.createdAt))
  }
  if(result.map {it.id}.distinct().size!=result.size) invalid()
  result
 }
 override suspend fun animals(farmerId: String)=mapped {
  val owner=allowedFarmer(farmerId);val wire=livestock ?: invalid()
  // The global totalActive includes ALL linked owners. Sum scoped farm totals instead.
  var active=0L;val animals=mutableListOf<AnimalSummary>()
  for(farm in owner.farms){
   val result=requests.execute {expected(wire.farmAnimals(it,farm.id,null,null,null))};active=Math.addExact(active,count(result.totalActive))
   (result.content ?: invalid()).forEach {a->
    if(a.ownerId!=owner.id || a.farmId!=farm.id) invalid()
    animals+=AnimalSummary(id(a.id),text(a.code),a.name,text(a.species),id(a.speciesId),AnimalStatus.entries.firstOrNull {it.name==a.status} ?: invalid(),id(a.farmId),id(a.ownerId),count(a.version))
   }
  }
  if(animals.map {it.id}.distinct().size!=animals.size) invalid()
  Inventory(active, animals, owner.farms.associate { it.id to it.name })
 }
 override suspend fun animal(farmerId: String,animalId: String)=mapped {
  val owner=allowedFarmer(farmerId);val wire=livestock ?: invalid();val target=id(animalId)
  val d=requests.execute {expected(wire.animal(it,target))};val farm=id(d.farmId)
  if(id(d.id)!=target || owner.farms.none {it.id==farm}) throw AuthFailure(AuthProblem.FORBIDDEN,403)
  val species=id(d.speciesId)
  d.birthDate?.let {if("birthDate" in animalInputErrors(NewAnimal(farm,species,AnimalSex.DESCONOCIDO,birthDate=it))) invalid()}
  AnimalDetail(target,text(d.code),d.name,text(d.species),species,AnimalSex.entries.firstOrNull {it.name==d.sex} ?: invalid(),d.breed,d.birthDate,
   AnimalStatus.entries.firstOrNull {it.name==d.status} ?: invalid(),farm,text(d.farmName),count(d.version),d.photoUrl,pe.novatick.anitec.features.livestock.infrastructure.recentCare(d.recentAttentions), d.attentionsCount?.let(::count))
 }

}
