package pe.novatick.anitec.features.livestock.domain

import pe.novatick.anitec.BuildConfig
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

internal object ClinicalTextLimits {
 const val SHORT = 150
 const val ATTENTION_DESCRIPTION = 2000 // Interface limit. The API stores TEXT.
 const val TREATMENT_DESCRIPTION = 1000 // Interface limit. The API stores TEXT.
 const val VACCINATION_NOTES = 4000
 const val CARE_CONTENT = 4000

 fun acceptsEdit(previous: String, proposed: String, max: Int): Boolean =
  proposed.length <= max || proposed.length < previous.length
}

data class ClinicalDraft(
 val treatments: List<CareTreatment> = emptyList(),
 val vaccinations: List<CareVaccination> = emptyList(),
 val careItems: List<String> = emptyList(),
) {
 val isEmpty: Boolean get() = treatments.isEmpty() && vaccinations.isEmpty() && careItems.isEmpty()
}

internal fun civilDateAt(epochMillis: Long, zone: TimeZone = TimeZone.getDefault()): String =
 SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = zone }.format(Date(epochMillis))

// On the lab the request validator uses the Lima JVM date. The domain also enforces UTC.
internal fun clinicalDateLimit(
 epochMillis: Long = System.currentTimeMillis(),
 validationZone: String = if (BuildConfig.API_ENVIRONMENT == "LAB") "America/Lima" else "UTC",
): String = minOf(
 civilDateAt(epochMillis, TimeZone.getTimeZone(validationZone)),
 civilDateAt(epochMillis, TimeZone.getTimeZone("UTC")),
)

internal enum class CareDateIssue { REQUIRED, INVALID, FUTURE }
internal fun careDateIssue(date: String, maxDate: String): CareDateIssue? = when {
 date.isBlank() -> CareDateIssue.REQUIRED
 !validCareDate(date) -> CareDateIssue.INVALID
 date > maxDate -> CareDateIssue.FUTURE
 else -> null
}

internal enum class CareTitleIssue { REQUIRED, TOO_LONG }
internal fun careTitleIssue(title: String): CareTitleIssue? = when {
 title.isBlank() -> CareTitleIssue.REQUIRED
 title.length > ClinicalTextLimits.SHORT -> CareTitleIssue.TOO_LONG
 else -> null
}

internal fun componentDateValid(date: String, today: String): Boolean = careDateIssue(date, today) == null

internal fun careItemValid(content: String): Boolean = content.isNotBlank() && content.length <= ClinicalTextLimits.CARE_CONTENT

internal fun CareTreatment.isValid(today: String): Boolean =
 !name.isNullOrBlank() && name.length <= ClinicalTextLimits.SHORT && description.isNotBlank() &&
 description.length <= ClinicalTextLimits.TREATMENT_DESCRIPTION && componentDateValid(date, today)

internal fun CareVaccination.isValid(today: String): Boolean =
 name.isNotBlank() && name.length <= ClinicalTextLimits.SHORT &&
 (observations?.length ?: 0) <= ClinicalTextLimits.VACCINATION_NOTES && componentDateValid(date, today)

internal fun ClinicalDraft.isValid(today: String = clinicalDateLimit()): Boolean =
 treatments.all { it.isValid(today) } && vaccinations.all { it.isValid(today) } &&
 careItems.size <= MAX_CARE_ITEMS && careItems.all(::careItemValid)
data class CareInstructions(val content: String, val authorName: String?, val updatedAt: String?)

internal val careSummaryOrder = compareByDescending<CareSummary> { it.date }.thenBy { it.id }
data class NewBasicCare(
 val animalId: String, val title: String, val description: String, val date: String,
 val draft: ClinicalDraft = ClinicalDraft(),
 val visitId: String? = null,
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
internal fun careAnimalIdValid(id: String): Boolean =
 runCatching { UUID.fromString(id).toString() == id.lowercase(Locale.ROOT) }.getOrDefault(false)

fun careInputValid(input: NewBasicCare, today: String = clinicalDateLimit()): Boolean =
 careAnimalIdValid(input.animalId) && careTitleIssue(input.title) == null && input.description.isNotBlank() &&
 input.description.length <= ClinicalTextLimits.ATTENTION_DESCRIPTION &&
 careDateIssue(input.date, today) == null
