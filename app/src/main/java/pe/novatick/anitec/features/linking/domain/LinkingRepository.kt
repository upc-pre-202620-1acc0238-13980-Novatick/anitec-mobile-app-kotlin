package pe.novatick.anitec.features.linking.domain

import pe.novatick.anitec.features.auth.domain.AuthFailure
import pe.novatick.anitec.features.auth.domain.AuthProblem
import pe.novatick.anitec.features.livestock.domain.AnimalSummary
import pe.novatick.anitec.features.livestock.domain.CareItem

internal fun List<AnimalSummary>.filterLinkedAnimals(search: String, speciesId: String?, farmId: String?): List<AnimalSummary> =
    filter { animal ->
        (farmId == null || animal.farmId == farmId) &&
            (speciesId == null || animal.speciesId == speciesId) &&
            (animal.code.contains(search, ignoreCase = true) || animal.name.orEmpty().contains(search, ignoreCase = true))
    }

data class Invitation(val id: String,val email: String,val status: String,val delivery: String,val sentAt: String)
data class PendingInvitation(val id: String,val farmerName: String,val sentDate: String)
data class VetLink(val id: String,val farmerId: String,val farmerName: String,val vetId: String,val vetName: String,val linkedAt: String)
data class LinkedFarm(val id: String,val name: String,val animals: Long)
data class LinkedFarmer(val id: String,val name: String,val animals: Long,val farms: List<LinkedFarm>)
data class LinkCapacity(val vetId: String,val allowed: Int,val active: Int,val revision: Long)
data class RecentCare(val animalId: String, val animalName: String?, val summary: pe.novatick.anitec.features.livestock.domain.CareSummary)
data class RecentCarePage(val entries: List<RecentCare>, val hasNext: Boolean)

interface LinkingRepository {
    val recentCareEnabled: Boolean get() = false
    suspend fun recentCare(page: Int, size: Int): RecentCarePage =
        throw AuthFailure(AuthProblem.FORBIDDEN, 403)
    val clinicalWritesEnabled: Boolean get() = false
    suspend fun editCare(
        original: pe.novatick.anitec.features.livestock.domain.BasicCare,
        input: pe.novatick.anitec.features.livestock.domain.NewBasicCare,
    ): pe.novatick.anitec.features.livestock.domain.BasicCare =
        throw AuthFailure(AuthProblem.FORBIDDEN, 403)
    suspend fun careItems(attentionId: String): List<CareItem> =
        throw AuthFailure(AuthProblem.FORBIDDEN, 403)
    suspend fun addCareItem(attentionId: String, animalId: String, content: String): CareItem =
        throw AuthFailure(AuthProblem.FORBIDDEN, 403)
    suspend fun medicalHistory(animalId: String): List<pe.novatick.anitec.features.livestock.domain.CareSummary> =
        throw pe.novatick.anitec.features.auth.domain.AuthFailure(pe.novatick.anitec.features.auth.domain.AuthProblem.FORBIDDEN)
    suspend fun createCare(farmerId:String,input:pe.novatick.anitec.features.livestock.domain.NewBasicCare):pe.novatick.anitec.features.livestock.domain.BasicCare = throw pe.novatick.anitec.features.auth.domain.AuthFailure(pe.novatick.anitec.features.auth.domain.AuthProblem.FORBIDDEN)
    suspend fun care(id:String,animalId:String):pe.novatick.anitec.features.livestock.domain.BasicCare = throw pe.novatick.anitec.features.auth.domain.AuthFailure(pe.novatick.anitec.features.auth.domain.AuthProblem.FORBIDDEN)
    suspend fun upcomingVisits(): List<FarmerVisit> = throw pe.novatick.anitec.features.auth.domain.AuthFailure(pe.novatick.anitec.features.auth.domain.AuthProblem.FORBIDDEN)
    suspend fun scheduleVisit(farmerId:String,animalId:String,scheduledAt:String,reason:String):String = throw pe.novatick.anitec.features.auth.domain.AuthFailure(pe.novatick.anitec.features.auth.domain.AuthProblem.FORBIDDEN)
    suspend fun rescheduleVisit(visit: HomeVisit, scheduledAt: Long): HomeVisit =
        throw pe.novatick.anitec.features.auth.domain.AuthFailure(pe.novatick.anitec.features.auth.domain.AuthProblem.FORBIDDEN)
    suspend fun todayVisits(day: VisitDay): List<HomeVisit> = throw pe.novatick.anitec.features.auth.domain.AuthFailure(pe.novatick.anitec.features.auth.domain.AuthProblem.FORBIDDEN)
    suspend fun observations(farmerId: String,animalId: String): List<pe.novatick.anitec.features.livestock.domain.AnimalObservation> = throw pe.novatick.anitec.features.auth.domain.AuthFailure(pe.novatick.anitec.features.auth.domain.AuthProblem.FORBIDDEN)
    suspend fun farms(farmerId: String): List<pe.novatick.anitec.features.livestock.domain.Farm> = throw pe.novatick.anitec.features.auth.domain.AuthFailure(pe.novatick.anitec.features.auth.domain.AuthProblem.FORBIDDEN)
    suspend fun animals(farmerId: String): pe.novatick.anitec.features.livestock.domain.Inventory = throw pe.novatick.anitec.features.auth.domain.AuthFailure(pe.novatick.anitec.features.auth.domain.AuthProblem.FORBIDDEN)
    suspend fun animal(farmerId: String,animalId: String): pe.novatick.anitec.features.livestock.domain.AnimalDetail = throw pe.novatick.anitec.features.auth.domain.AuthFailure(pe.novatick.anitec.features.auth.domain.AuthProblem.FORBIDDEN)
    suspend fun links(): List<VetLink>
    suspend fun invite(email: String,language: String): Invitation
    suspend fun pending(): List<PendingInvitation>
    suspend fun respond(id: String,accept: Boolean): Invitation
    suspend fun farmers(): List<LinkedFarmer>
    suspend fun capacity(): LinkCapacity
    suspend fun revoke(id: String)
}
fun validVetEmail(value: String): Boolean = value.trim().let {it.length<=150 && Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(it)}
