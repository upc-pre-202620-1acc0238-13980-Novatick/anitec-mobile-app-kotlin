package pe.novatick.anitec.features.livestock.domain
import java.text.SimpleDateFormat
import java.text.ParsePosition
import java.util.*

data class CareSummary(val id:String,val title:String,val vetName:String,val date:String,val summary:String)
data class BasicCare(val id:String,val animalId:String,val title:String,val description:String,val date:String,val veterinarianId:String,val vetName:String,
 val treatments: List<CareTreatment> = emptyList(),
 val vaccinations: List<CareVaccination> = emptyList(),
 val instructions: CareInstructions? = null,
 val version: Long? = null,
)
data class CareTreatment(val description: String, val date: String, val name: String? = null)
data class CareVaccination(val name: String, val date: String, val observations: String? = null)
enum class CareItemSource { INDEPENDENT, LEGACY }
data class CareItem(
 val id: String, val attentionId: String, val content: String, val authorId: String,
 val authorName: String?, val createdAt: String, val source: CareItemSource,
)

internal const val MAX_CARE_ITEMS = 50

data class ClinicalDraft(
 val treatments: List<CareTreatment> = emptyList(),
 val vaccinations: List<CareVaccination> = emptyList(),
 val careItems: List<String> = emptyList(),
) {
 val isEmpty: Boolean get() = treatments.isEmpty() && vaccinations.isEmpty() && careItems.isEmpty()
}

internal fun clinicalToday(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
 timeZone = TimeZone.getTimeZone("UTC")
}.format(Date())

internal fun componentDateValid(date: String, today: String = clinicalToday()): Boolean =
 validCareDate(date) && date <= today

internal fun careItemValid(content: String): Boolean = content.isNotBlank() && content.length <= 4000

internal fun CareTreatment.isValid(today: String): Boolean =
 !name.isNullOrBlank() && name.length <= 150 && description.isNotBlank() && componentDateValid(date, today)

internal fun CareVaccination.isValid(today: String): Boolean =
 name.isNotBlank() && name.length <= 150 && (observations?.length ?: 0) <= 4000 && componentDateValid(date, today)

internal fun ClinicalDraft.isValid(today: String = clinicalToday()): Boolean =
 treatments.all { it.isValid(today) } && vaccinations.all { it.isValid(today) } &&
 careItems.size <= MAX_CARE_ITEMS && careItems.all(::careItemValid)
data class CareInstructions(val content: String, val authorName: String?, val updatedAt: String?)

internal val careSummaryOrder = compareByDescending<CareSummary> { it.date }.thenBy { it.id }
data class NewBasicCare(
 val animalId: String, val title: String, val description: String, val date: String,
 val draft: ClinicalDraft = ClinicalDraft(),
)
fun careDateLabel(value:String,locale:Locale):String {
 val zone=TimeZone.getTimeZone("UTC")
 val date=SimpleDateFormat("yyyy-MM-dd",Locale.US).apply{timeZone=zone;isLenient=false}.parse(value)!!
 return SimpleDateFormat(if(locale.language=="es")"d MMM yyyy" else "MMM d, yyyy",locale).apply{timeZone=zone}.format(date)
}
fun validCareDate(value:String):Boolean {
 val parser=SimpleDateFormat("yyyy-MM-dd",Locale.US).apply{isLenient=false;timeZone=TimeZone.getTimeZone("UTC")};val pos=ParsePosition(0)
 return value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) && parser.parse(value,pos)!=null && pos.index==value.length
}
fun careInputValid(input:NewBasicCare,today:String=SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date()))=
 runCatching{UUID.fromString(input.animalId).toString()==input.animalId.lowercase(Locale.ROOT)}.getOrDefault(false) &&
 input.title.isNotBlank() && input.title.length<=150 && input.description.isNotBlank() && validCareDate(input.date) && input.date<=today
