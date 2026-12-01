package pe.novatick.anitec.linking
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.*
import org.junit.*
import org.junit.Assert.*
import pe.novatick.anitec.core.network.AuthorizedRequests
import pe.novatick.anitec.features.auth.domain.*
import pe.novatick.anitec.features.auth.infrastructure.Envelope
import pe.novatick.anitec.features.linking.infrastructure.*
import pe.novatick.anitec.features.linking.domain.filterLinkedAnimals
import pe.novatick.anitec.features.livestock.domain.*
import pe.novatick.anitec.features.livestock.infrastructure.LivestockApi
import retrofit2.*
import retrofit2.converter.gson.GsonConverterFactory

class BasicCareRepositoryTest {
 private val server=MockWebServer();private var role=Role.VETERINARIO;private var afterResponse:()->Unit={}
 private val owner="10000000-0000-4000-8000-000000000001";private val vet="20000000-0000-4000-8000-000000000001";private val animal="60000000-0000-4000-8000-000000000001";private val farm="50000000-0000-4000-8000-000000000001";private val care="90000000-0000-4000-8000-000000000001"
 private lateinit var repo: LinkingRepositoryImpl
 private lateinit var labRepo: LinkingRepositoryImpl
 private val input get()=NewBasicCare(animal," Control ","Description","2020-02-29")
 @Before fun setup() {
  server.start()
  val retrofit = Retrofit.Builder().baseUrl(server.url("/api/v1/")).buildConverter().build()
  val auth = object : AuthorizedRequests {
   override suspend fun <T> execute(request: suspend (String) -> Response<Envelope<T>>): T {
    val response = request("Bearer synthetic")
    afterResponse()
    if (!response.isSuccessful) throw AuthFailure(AuthProblem.SERVER, response.code())
    return response.body()!!.data!!
   }
  }
  fun repository(writesEnabled: Boolean) = LinkingRepositoryImpl(
   retrofit.create(LinkingApi::class.java), auth, retrofit.create(LivestockApi::class.java), writesEnabled,
  ) { Profile(if (role == Role.GANADERO) owner else vet, "qa@example.invalid", "QA", "User", role) }
  repo = repository(false)
  labRepo = repository(true)
 }
 private fun Retrofit.Builder.buildConverter()=addConverterFactory(GsonConverterFactory.create())
 @After fun stop(){server.shutdown()}
 private fun reply(data:String,code:Int=200){server.enqueue(MockResponse().setResponseCode(code).setHeader("Content-Type","application/json").setBody("""{"success":true,"data":$data}"""))}
 private fun detail(id:String=care)="""{"id":"$id","animalId":"$animal","title":"Control","description":"Description","attentionDate":"2020-02-29","veterinarianId":"$vet","vetName":"QA Vet"}"""
 private fun scope(animalFarm:String=farm,attentionsCount:Long=0){reply("""{"activeLinksCount":1,"farmers":[{"farmerId":"$owner","farmerName":"Farmer","animalsCount":1,"farms":[{"farmId":"$farm","farmName":"Farm","animalsCount":1}]}]}""");reply("""{"id":"$animal","code":"AN-001","species":"Bovino","speciesId":"70000000-0000-4000-8000-000000000001","sex":"HEMBRA","status":"ACTIVO","farmId":"$animalFarm","farmName":"Farm","version":0,"attentionsCount":$attentionsCount,"recentAttentions":[]}""")}
 @Test fun exactFourFieldPost201AndServerTitleTrimming()=runBlocking{scope();reply(detail(),201);assertEquals(care,repo.createCare(owner,input).id);server.takeRequest();server.takeRequest();val request=server.takeRequest();assertEquals("/api/v1/attentions",request.path);assertEquals("POST",request.method);val json=com.google.gson.JsonParser.parseString(request.body.readUtf8()).asJsonObject;assertEquals(setOf("animalId","title","description","attentionDate"),json.keySet());assertEquals(input.title,json["title"].asString);assertEquals(input.date,json["attentionDate"].asString)}
 @Test fun roleAndValidationNeverWrite()=runBlocking{role=Role.GANADERO;try{repo.createCare(owner,input);fail()}catch(e:AuthFailure){assertEquals(403,e.status)};role=Role.VETERINARIO;try{repo.createCare(owner,input.copy(title="x".repeat(151)));fail()}catch(e:AuthFailure){assertEquals(400,e.status)};assertEquals(0,server.requestCount)}
 @Test fun ownerCanReadButWrongAnimalAndHttpErrorsNeverBecomeData()=runBlocking{role=Role.GANADERO;reply(detail());assertEquals(care,repo.care(care,animal).id);assertEquals("/api/v1/attentions/$care",server.takeRequest().path);reply(detail());try{repo.care(care,farm);fail()}catch(e:AuthFailure){assertEquals(AuthProblem.INVALID_RESPONSE,e.problem)};server.enqueue(MockResponse().setResponseCode(403));try{repo.care(care,animal);fail()}catch(e:AuthFailure){assertEquals(403,e.status)}}
 @Test fun failedPostDoesNotRetryOrInventSuccess()=runBlocking{scope();server.enqueue(MockResponse().setResponseCode(503));try{repo.createCare(owner,input);fail()}catch(e:AuthFailure){assertEquals(503,e.status)};assertEquals(3,server.requestCount)}
 @Test fun latestMetadataKeepsUnknownDistinctFromEmptyAndSortsCivilDates(){
  assertNull(pe.novatick.anitec.features.livestock.infrastructure.recentCare(null));assertTrue(pe.novatick.anitec.features.livestock.infrastructure.recentCare(emptyList())!!.isEmpty())
  val rows=listOf(pe.novatick.anitec.features.livestock.infrastructure.CareSummaryDto(care,"Old","Vet","2020-02-29","Old"),pe.novatick.anitec.features.livestock.infrastructure.CareSummaryDto(animal,"New","Vet","2021-01-01","New"))
  assertEquals("New",pe.novatick.anitec.features.livestock.infrastructure.recentCare(rows)!!.first().title)
 }
 @Test fun revokedLinkBeforePreflightNeverWrites()=runBlocking {
  reply("""{"activeLinksCount":0,"farmers":[]}""")
  try{repo.createCare(owner,input);fail()}catch(e:AuthFailure){assertEquals(403,e.status)}
  assertEquals(1,server.requestCount);assertEquals("GET",server.takeRequest().method)
 }
 @Test fun animalFromAnotherFarmNeverWrites()=runBlocking {
  scope(care)
  try{repo.createCare(owner,input);fail()}catch(e:AuthFailure){assertEquals(403,e.status)}
  assertEquals(2,server.requestCount);repeat(2){assertEquals("GET",server.takeRequest().method)}
 }
 @Test fun revocationBetweenPreflightAndPostIsNotSuccessOrRetry()=runBlocking {
  scope();server.enqueue(MockResponse().setResponseCode(403))
  try{repo.createCare(owner,input);fail()}catch(e:AuthFailure){assertEquals(403,e.status)}
  assertEquals(3,server.requestCount);server.takeRequest();server.takeRequest();assertEquals("POST",server.takeRequest().method)
 }
 @Test fun ownerForbiddenReadDoesNotReturnForeignCare()=runBlocking {
  role=Role.GANADERO;server.enqueue(MockResponse().setResponseCode(403))
  try{repo.care(care,animal);fail()}catch(e:AuthFailure){assertEquals(403,e.status)}
  assertEquals(1,server.requestCount);assertEquals("GET",server.takeRequest().method)
 }
 @Test fun accountChangeDuringReadDiscardsPreviousAccountResponse()=runBlocking {
  reply(detail());afterResponse={role=Role.GANADERO}
  try{repo.care(care,animal);fail()}catch(e:AuthFailure){assertEquals(AuthProblem.RELOGIN,e.problem)}
  assertEquals(1,server.requestCount)
 }
 @Test fun accountChangeDuringPostCannotConfirmSavedForNewAccount()=runBlocking {
  scope();reply(detail(),201);afterResponse={if(server.requestCount==3)role=Role.GANADERO}
  try{repo.createCare(owner,input);fail()}catch(e:AuthFailure){assertEquals(AuthProblem.RELOGIN,e.problem)}
  assertEquals(3,server.requestCount)
 }
 @Test fun historyUsesAnimalUuidAndReturnsZeroOneAndAllRowsInStableOrder()=runBlocking {
  val newer="90000000-0000-4000-8000-000000000003"
  val older="90000000-0000-4000-8000-000000000002"
  for (viewer in listOf(Role.GANADERO, Role.VETERINARIO)) {
   role=viewer
   reply("[]")
   assertTrue(repo.medicalHistory(animal).isEmpty())
   reply("[ "+detail()+" ]")
   assertEquals(care,repo.medicalHistory(animal).single().id)
   val next=detail(newer).replace("2020-02-29","2021-01-01")
   reply("["+detail(older)+","+detail()+","+next+"]")
   assertEquals(listOf(newer,care,older),repo.medicalHistory(animal).map{it.id})
   repeat(3) {
    val request=server.takeRequest()
    assertEquals("GET",request.method)
    assertEquals("/api/v1/animals/$animal/medical-history",request.path)
   }
  }
 }
 @Test fun historyRejectsMismatchedOrRepeatedEntriesAndDenials()=runBlocking {
  for (body in listOf("["+detail().replace(animal,farm)+"]","["+detail()+","+detail()+"]")) {
   reply(body)
   try{repo.medicalHistory(animal);fail()}catch(e:AuthFailure){assertEquals(AuthProblem.INVALID_RESPONSE,e.problem)}
  }
  for (status in listOf(401,403,404)) {
   server.enqueue(MockResponse().setResponseCode(status))
   try{repo.medicalHistory(animal);fail()}catch(e:AuthFailure){assertEquals(status,e.status)}
  }
  assertEquals(5,server.requestCount)
 }
 @Test fun historyDiscardsResponseAfterAccountChange()=runBlocking {
  afterResponse={role=Role.GANADERO}
  reply("[ "+detail()+" ]")
  try{repo.medicalHistory(animal);fail()}catch(e:AuthFailure){assertEquals(AuthProblem.RELOGIN,e.problem)}
 }
 @Test fun fullDetailReadsContractualClinicalFieldsAndNullableInstructions()=runBlocking {
  val clinical=detail().dropLast(1)+""","treatments":[{"description":"Curación","date":"2020-02-29"}],"vaccinations":[{"name":"Vacuna QA","date":"2020-02-28"}],"instructions":{"content":"Reposo","authorName":"QA Vet","updatedAt":"2020-02-29T18:00:00Z"}}"""
  reply(clinical)
  val result=repo.care(care,animal)
  assertEquals(CareTreatment("Curación","2020-02-29"),result.treatments.single())
  assertEquals(CareVaccination("Vacuna QA","2020-02-28"),result.vaccinations.single())
  assertEquals(CareInstructions("Reposo","QA Vet","2020-02-29T18:00:00Z"),result.instructions)
  assertEquals("/api/v1/attentions/$care",server.takeRequest().path)
  reply(detail().dropLast(1)+""","treatments":[],"vaccinations":[],"instructions":null}""")
  val empty=repo.care(care,animal)
  assertTrue(empty.treatments.isEmpty())
  assertTrue(empty.vaccinations.isEmpty())
  assertNull(empty.instructions)
 }
 @Test fun linkedFarmMenuIncludesEmptyFarmsAndFiltersByIdAndSpecies()=runBlocking {
  val second="50000000-0000-4000-8000-000000000002"
  val empty="50000000-0000-4000-8000-000000000003"
  val bovine="70000000-0000-4000-8000-000000000001"
  val ovine="70000000-0000-4000-8000-000000000002"
  reply("""{"activeLinksCount":1,"farmers":[{"farmerId":"$owner","farmerName":"QA","animalsCount":2,"farms":[{"farmId":"$farm","farmName":"Demo","animalsCount":1},{"farmId":"$second","farmName":"Demo","animalsCount":1},{"farmId":"$empty","farmName":"Vacía","animalsCount":0}]}]}""")
  fun animalRow(id:String,location:String,kind:String,code:String) =
   """{"id":"$id","code":"$code","species":"QA","speciesId":"$kind","farmId":"$location","ownerId":"$owner","status":"ACTIVO","version":0}"""
  val cow=animalRow(animal,farm,bovine,"BOV-001")
  val sheep=animalRow(care,second,ovine,"OV-001")
  reply("""{"totalActive":1,"content":[$cow]}""")
  reply("""{"totalActive":1,"content":[$sheep]}""")
  reply("""{"totalActive":0,"content":[]}""")
  val inventory=repo.animals(owner)
  assertEquals(mapOf(farm to "Demo",second to "Demo",empty to "Vacía"),inventory.farmNames)
  assertEquals(listOf(animal,care),inventory.content.filterLinkedAnimals("",null,null).map{it.id})
  assertEquals(listOf(animal),inventory.content.filterLinkedAnimals("bov",bovine,farm).map{it.id})
  assertEquals(listOf(care),inventory.content.filterLinkedAnimals("",ovine,second).map{it.id})
  assertTrue(inventory.content.filterLinkedAnimals("",ovine,farm).isEmpty())
  assertTrue(inventory.content.filterLinkedAnimals("",null,empty).isEmpty())
  server.takeRequest()
  for (farmId in listOf(farm,second,empty)) assertEquals("/api/v1/farms/$farmId/animals",server.takeRequest().path)
 }
 @Test fun linkedAnimalKeepsServerAttentionTotalBeyondPreviewSize()=runBlocking {
  scope(attentionsCount=12)
  val result=repo.animal(owner,animal)
  assertEquals(12L,result.attentionsCount)
  assertTrue(result.recentCare!!.isEmpty())
  assertEquals("Farm",result.farmName)
 }
 private val draft = ClinicalDraft(
  treatments = listOf(CareTreatment("Clean wound", "2020-02-29", "Cleaning"), CareTreatment("Protect", "2020-02-29", "Bandage")),
  vaccinations = listOf(CareVaccination("A", "2020-02-29", "Dose verified"), CareVaccination("B", "2020-02-29")),
  careItems = listOf("Monitor hydration", "Check appetite"),
 )

 @Test fun onePostIncludesEveryEmbeddedComponentAndKeepsVaccineNotesOptional() = runBlocking {
  scope()
  reply(detail().dropLast(1) + ""","version":0,"treatments":[{"name":"Bandage","description":"Protect","date":"2020-02-29"},{"name":"Cleaning","description":"Clean wound","date":"2020-02-29"}],"vaccinations":[{"name":"A","date":"2020-02-29","observations":"Dose verified"},{"name":"B","date":"2020-02-29"}]}""", 201)
  val created = labRepo.createCare(owner, input.copy(draft = draft))
  assertEquals(setOf("Cleaning", "Bandage"), created.treatments.map { it.name }.toSet())
  assertEquals("Dose verified", created.vaccinations.first().observations)
  repeat(2) { assertEquals("GET", server.takeRequest().method) }
  val post = server.takeRequest()
  assertEquals("/api/v1/attentions", post.path)
  assertEquals("POST", post.method)
  val json = com.google.gson.JsonParser.parseString(post.body.readUtf8()).asJsonObject
  assertEquals(2, json.getAsJsonArray("treatments").size())
  assertEquals("2020-02-29", json.getAsJsonArray("treatments")[0].asJsonObject["appliedDate"].asString)
  val vaccines = json.getAsJsonArray("vaccinations")
  assertEquals("Dose verified", vaccines[0].asJsonObject["observations"].asString)
  assertFalse(vaccines[1].asJsonObject.has("observations"))
  assertEquals(draft.careItems, json.getAsJsonArray("careItems").map { it.asJsonObject["content"].asString })
  assertEquals(3, server.requestCount)
 }

 @Test fun stagingNeverDropsComponentsOrSendsAnExtendedPost() = runBlocking {
  val failure = runCatching { repo.createCare(owner, input.copy(draft = draft)) }.exceptionOrNull()
  assertEquals(403, (failure as AuthFailure).status)
  assertEquals(0, server.requestCount)
 }

 @Test fun anExpandedPostWithALegacyResponseIsUnconfirmedAndNeverRetried() = runBlocking {
  scope()
  reply(detail(), 201)
  val failure = runCatching { labRepo.createCare(owner, input.copy(draft = draft)) }.exceptionOrNull()
  assertEquals(AuthProblem.INVALID_RESPONSE, (failure as AuthFailure).problem)
  assertEquals(3, server.requestCount)
 }

 @Test fun careItemsKeepLegacyAndIndependentEntriesAndRejectForeignData() = runBlocking {
  role = Role.GANADERO
  val legacy = careItem(care, "LEGACY")
  val item = careItem(animal, "INDEPENDENT")
  reply("[$legacy,$item]")
  assertEquals(listOf(CareItemSource.LEGACY, CareItemSource.INDEPENDENT), labRepo.careItems(care).map { it.source })
  assertEquals("/api/v1/attentions/$care/care-items", server.takeRequest().path)
  reply("[$item,$item]")
  val duplicate = runCatching { labRepo.careItems(care) }.exceptionOrNull()
  assertEquals(AuthProblem.INVALID_RESPONSE, (duplicate as AuthFailure).problem)
  reply("["+legacy.replace(care, farm)+"]")
  val foreign = runCatching { labRepo.careItems(care) }.exceptionOrNull()
  assertEquals(AuthProblem.INVALID_RESPONSE, (foreign as AuthFailure).problem)
  val denied = runCatching { labRepo.addCareItem(care, animal, "Monitor") }.exceptionOrNull()
  assertEquals(403, (denied as AuthFailure).status)
  assertEquals(3, server.requestCount)
 }

 @Test fun authorCanAppendOneCareItemButAnotherVeterinarianCannotPost() = runBlocking {
  val current = detail().dropLast(1) + ",\"version\":0}"
  reply(current.replace(vet, owner))
  val forbidden = runCatching { labRepo.addCareItem(care, animal, "Monitor") }.exceptionOrNull()
  assertEquals(403, (forbidden as AuthFailure).status)
  assertEquals(1, server.requestCount)
  assertEquals("GET", server.takeRequest().method)
  reply(current)
  reply(careItem(animal, "INDEPENDENT"), 201)
  assertEquals("Monitor", labRepo.addCareItem(care, animal, " Monitor ").content)
  assertEquals("GET", server.takeRequest().method)
  val request = server.takeRequest()
  assertEquals("POST", request.method)
  assertEquals("/api/v1/attentions/$care/care-items", request.path)
  assertEquals("""{"content":"Monitor"}""", request.body.readUtf8())
 }

 private fun careItem(id: String, source: String) =
  """{"id":"$id","attentionId":"$care","authorId":"$vet","authorName":"QA Vet","content":"Monitor","createdAt":"2020-02-29T16:00:00.123Z","source":"$source"}"""

 @Test fun ownerReadsPagedRecentCareAndVeterinarianNeverDispatchesIt() = runBlocking {
  role = Role.GANADERO
  reply("""{"page":0,"size":3,"hasNext":false,"content":[{"attentionId":"$care","animalId":"$animal","animalName":"Luna","veterinarianId":"$vet","vetName":"QA","title":"Control","attentionDate":"2020-02-29","careCreatedAt":"2020-03-01T00:00:00Z","summary":"Care"}]}""")
  val page = labRepo.recentCare(0, 3)
  assertFalse(page.hasNext)
  assertEquals(animal, page.entries.single().animalId)
  assertEquals(care, page.entries.single().summary.id)
  assertEquals("/api/v1/attentions/recent-care?page=0&size=3", server.takeRequest().path)
  role = Role.VETERINARIO
  val rejected = runCatching { labRepo.recentCare(0, 3) }.exceptionOrNull() as AuthFailure
  assertEquals(403, rejected.status)
  assertEquals(1, server.requestCount)
 }

 @Test fun visitRegistrationSendsRealVisitIdOnceAndKeepsDuplicateFailure() = runBlocking {
  scope()
  reply(detail(), 201)
  val visit = input.copy(visitId = farm)
  assertEquals(care, labRepo.createCare(owner, visit).id)
  repeat(2) { assertEquals("GET", server.takeRequest().method) }
  val post = server.takeRequest()
  assertEquals("POST", post.method)
  assertEquals(farm, com.google.gson.JsonParser.parseString(post.body.readUtf8()).asJsonObject["visitId"].asString)
  scope()
  server.enqueue(MockResponse().setResponseCode(409))
  assertEquals(409, (runCatching { labRepo.createCare(owner, visit) }.exceptionOrNull() as AuthFailure).status)
  assertEquals(6, server.requestCount)
 }

 @Test fun versionedEditUsesOnlyGeneralFieldsAndRejectsStaleSnapshots() = runBlocking {
  val original = BasicCare(care, animal, "Old", "Old", "2020-02-28", vet, "QA Vet", version = 3)
  val latest = detail().dropLast(1)
  reply(latest + ",\"version\":3}")
  reply(latest + ",\"version\":4}")
  val edited = labRepo.editCare(original, input)
  assertEquals(4L, edited.version)
  assertEquals("GET", server.takeRequest().method)
  val write = server.takeRequest()
  assertEquals("PUT", write.method)
  assertEquals("/api/v1/attentions/$care", write.path)
  val body = com.google.gson.JsonParser.parseString(write.body.readUtf8()).asJsonObject
  assertEquals(setOf("title", "description", "attentionDate", "expectedVersion"), body.keySet())
  assertEquals(3, body["expectedVersion"].asInt)
  reply(latest + ",\"version\":4}")
  val conflict = runCatching { labRepo.editCare(original, input) }.exceptionOrNull() as AuthFailure
  assertEquals("ATTENTION_VERSION_CONFLICT", conflict.code)
  assertEquals(3, server.requestCount)
  role = Role.GANADERO
  assertEquals(403, (runCatching { labRepo.editCare(original, input) }.exceptionOrNull() as AuthFailure).status)
  assertEquals(3, server.requestCount)
 }

}
