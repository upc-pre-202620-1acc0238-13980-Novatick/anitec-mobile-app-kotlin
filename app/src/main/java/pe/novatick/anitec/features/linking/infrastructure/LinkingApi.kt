package pe.novatick.anitec.features.linking.infrastructure
import androidx.annotation.Keep
import pe.novatick.anitec.features.auth.infrastructure.Envelope
import retrofit2.Response
import retrofit2.http.*
@Keep data class InvitationDto(val invitationId: String?,val vetEmail: String?,val status: String?,val emailDelivery: String?,val sentAt: String?)
@Keep data class PendingDto(val invitationId: String?,val farmerName: String?,val sentDate: String?)
@Keep data class LinkDto(val linkId: String?,val farmerId: String?,val farmerName: String?,val vetId: String?,val vetName: String?,val linkedAt: String?,val status: String?)
@Keep data class LinksDto(val activeLinksCount: Long?,val links: List<LinkDto>?)
@Keep data class FarmDto(val farmId: String?,val farmName: String?,val animalsCount: Long?)
@Keep data class FarmerDto(val farmerId: String?,val farmerName: String?,val animalsCount: Long?,val farms: List<FarmDto>?)
@Keep data class FarmersDto(val activeLinksCount: Long?,val farmers: List<FarmerDto>?)
@Keep data class CapacityDto(val vetId: String?,val allowedRanchers: Int?,val activeLinks: Int?,val lastPlanRevision: Long?)
@Keep data class RevokeDto(val linkId: String?,val status: String?,val revokedAt: String?)
@Keep data class InviteRequest(val vetEmail: String)
@Keep data class RespondRequest(val action: String)
interface LinkingApi {
 @GET("attentions/recent-care")
 suspend fun recentCare(@Header("Authorization") jwt: String, @Query("page") page: Int, @Query("size") size: Int): Response<Envelope<RecentCarePageDto>>
 @POST("attentions") suspend fun createCare(@Header("Authorization") jwt:String,@Body request:BasicCareRequest):Response<Envelope<BasicCareDto>>
 @GET("animals/{animalId}/medical-history")
 suspend fun medicalHistory(@Header("Authorization") jwt: String, @Path("animalId") animalId: String): Response<Envelope<List<BasicCareDto>>>
 @GET("attentions/{id}") suspend fun care(@Header("Authorization") jwt:String,@Path("id") id:String):Response<Envelope<BasicCareDto>>
 @PUT("attentions/{id}")
 suspend fun editCare(@Header("Authorization") jwt: String, @Path("id") id: String, @Body input: CareEditRequest): Response<Envelope<BasicCareDto>>
 @GET("attentions/{id}/care-items")
 suspend fun careItems(@Header("Authorization") jwt: String, @Path("id") id: String): Response<Envelope<List<CareItemDto>>>
 @POST("attentions/{id}/care-items")
 suspend fun addCareItem(@Header("Authorization") jwt: String, @Path("id") id: String, @Body input: CareItemRequest): Response<Envelope<CareItemDto>>
 @GET("visits/upcoming") suspend fun upcomingVisits(@Header("Authorization") jwt:String):Response<Envelope<List<FarmerVisitDto>>>
 @POST("visits/schedule") suspend fun scheduleVisit(@Header("Authorization") jwt:String,@Body request:ScheduleVisitRequest):Response<Envelope<ScheduledVisitDto>>
 @PATCH("visits/{id}/schedule")
 suspend fun rescheduleVisit(@Header("Authorization") jwt: String, @Path("id") id: String, @Body request: RescheduleVisitRequest): Response<Envelope<ScheduledVisitDto>>
 @GET("visits") suspend fun visits(@Header("Authorization") jwt: String,@Query("from") from: String,@Query("to") to: String): Response<Envelope<List<HomeVisitDto>>>
 @GET("vet-links") suspend fun links(@Header("Authorization") jwt: String): Response<Envelope<LinksDto>>
 @POST("invitations") suspend fun invite(@Header("Authorization") jwt: String,@Header("Accept-Language") language: String,@Body body: InviteRequest): Response<Envelope<InvitationDto>>
 @GET("invitations/pending") suspend fun pending(@Header("Authorization") jwt: String): Response<Envelope<List<PendingDto>>>
 @PUT("invitations/{id}/respond") suspend fun respond(@Header("Authorization") jwt: String,@Path("id") id: String,@Body body: RespondRequest): Response<Envelope<InvitationDto>>
 @GET("vet-links/my-farmers") suspend fun farmers(@Header("Authorization") jwt: String): Response<Envelope<FarmersDto>>
 @GET("vet-links/capacity") suspend fun capacity(@Header("Authorization") jwt: String): Response<Envelope<CapacityDto>>
 @DELETE("vet-links/{id}") suspend fun revoke(@Header("Authorization") jwt: String,@Path("id") id: String): Response<Envelope<RevokeDto>>
}
@Keep data class RecentCarePageDto(val content: List<RecentCareDto>?, val page: Int?, val size: Int?, val hasNext: Boolean?)
@Keep data class RecentCareDto(
 val attentionId: String?, val animalId: String?, val animalName: String?, val veterinarianId: String?,
 val vetName: String?, val title: String?, val attentionDate: String?, val careCreatedAt: String?, val summary: String?,
)
@Keep data class BasicCareRequest(
 val animalId: String, val title: String, val description: String, val attentionDate: String,
 val treatments: List<TreatmentRequest>? = null,
 val vaccinations: List<VaccinationRequest>? = null,
 val careItems: List<CareItemRequest>? = null,
 val visitId: String? = null,
)
@Keep data class TreatmentRequest(val name: String, val description: String, val appliedDate: String)
@Keep data class VaccinationRequest(val name: String, val appliedDate: String, val observations: String?)
@Keep data class CareEditRequest(val expectedVersion: Long, val title: String, val description: String, val attentionDate: String)
@Keep data class CareItemRequest(val content: String)
@Keep data class CareItemDto(
 val id: String?, val attentionId: String?, val content: String?, val authorId: String?,
 val authorName: String?, val createdAt: String?, val source: String?,
)
@Keep data class BasicCareDto(val id:String?,val animalId:String?,val title:String?,val description:String?,val attentionDate:String?,val veterinarianId:String?,val vetName:String?,
 val treatments: List<CareTreatmentDto>?,
 val vaccinations: List<CareVaccinationDto>?,
 val instructions: CareInstructionsDto?,
 val version: Long? = null,
)
@Keep data class CareTreatmentDto(val description: String?, val date: String?, val name: String? = null)
@Keep data class CareVaccinationDto(val name: String?, val date: String?, val observations: String? = null)
@Keep data class CareInstructionsDto(val content: String?, val authorName: String?, val updatedAt: String?)
@Keep data class FarmerVisitDto(val id:String?,val animalId:String?,val animalName:String?,val animalCode:String?,val farmerName:String?,val vetName:String?,val type:String?,val scheduledAt:String?,val status:String?,val reason:String?)
@Keep data class HomeVisitDto(val id:String?,val animalId:String?,val animalName:String?,val farmerId:String?,val farmerName:String?,val type:String?,val scheduledAt:String?,val status:String?,val reason:String?,val attentionId:String?=null)
@Keep data class RescheduleVisitRequest(val scheduledAt: String)
@Keep data class ScheduleVisitRequest(val animalId:String,val scheduledAt:String,val reason:String)
@Keep data class ScheduledVisitDto(val id:String?,val animalId:String?,val farmerId:String?,val type:String?,val scheduledAt:String?,val status:String?,val reason:String?)
