package com.communityconnect.data

import com.communityconnect.BuildConfig
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.PUT
import retrofit2.http.Query
import retrofit2.http.QueryMap
import retrofit2.http.Streaming
import okhttp3.ResponseBody
import retrofit2.http.Part
import retrofit2.http.PartMap
import retrofit2.http.Path
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import java.util.concurrent.TimeUnit
import java.io.IOException

data class Branch(val id: Int, val name: String)
data class User(val id: Int, val name: String, val email: String, val role: String)
data class Message(val message: String)
data class LoginRequest(val email: String, val password: String)
data class LoginResponse(val token: String, val user: User)
data class OtpRequest(val email: String, val otp: String)
data class EmailRequest(val email: String)

// Gson leaves null fields out, so students and faculty send only their own fields
data class RegisterRequest(
    val role: String, val name: String, val email: String, val password: String, val branchId: Int,
    val rollNo: String? = null, val batchYear: Int? = null, val semester: Int? = null,
    val employeeId: String? = null
)

data class Dashboard(val total: Int, val pending: Int, val approved: Int, val rejected: Int, val approvedHours: Double)
data class Totals(
    val students: Int, val faculty: Int, val pendingFaculty: Int,
    val programs: Int, val activities: Int, val approvedHours: Double
)
data class Count(val label: String, val value: Int)
data class Analytics(val totals: Totals, val byStatus: List<Count>, val byCategory: List<Count>, val byBranch: List<Count>)

// MySQL sends true/false as 1/0, hence Int for joined and isRead
data class Program(
    val id: Int, val title: String, val description: String, val startDate: String, val endDate: String,
    val status: String, val faculty: String, val joined: Int
)
data class Category(val id: Int, val name: String)
data class ActivityFile(val id: Int, val kind: String, val name: String, val latitude: Double?, val longitude: Double?)
data class ActivityItem(
    val id: Int, val title: String, val description: String, val activityDate: String, val hours: Double,
    val status: String, val feedback: String?, val category: String, val program: String, val student: String,
    val files: List<ActivityFile>?
)
data class Notice(val id: Int, val message: String, val isRead: Int)
data class Achievement(val id: Int, val title: String, val awardedOn: String)
data class Profile(
    val name: String, val email: String, val rollNo: String, val batchYear: Int, val semester: Int, val branch: String
)
data class SemesterRequest(val semester: Int)
data class ProgramRequest(
    val title: String, val description: String, val startDate: String, val endDate: String,
    val status: String, val facultyId: Int? = null
)
data class Participant(val id: Int, val name: String, val email: String, val roll_no: String, val semester: Int, val branch: String)
data class AwardRequest(val studentId: Int, val title: String)
data class ReviewRequest(val status: String, val feedback: String?)
data class ManagedUser(
    val id: Int, val name: String, val email: String, val status: String, val email_verified: Int,
    val branch: String?, val roll_no: String?, val batch_year: Int?, val semester: Int?, val employee_id: String?
)
data class StatusRequest(val status: String)
data class NamedItem(val id: Int, val name: String, val active: Int)
data class NameRequest(val name: String? = null, val active: Boolean? = null)

interface Api {
    @GET("api/branches") suspend fun branches(): List<Branch>
    @POST("api/auth/register") suspend fun register(@Body body: RegisterRequest): Message
    @POST("api/auth/verify-otp") suspend fun verifyOtp(@Body body: OtpRequest): Message
    @POST("api/auth/resend-otp") suspend fun resendOtp(@Body body: EmailRequest): Message
    @POST("api/auth/login") suspend fun login(@Body body: LoginRequest): LoginResponse
    @GET("api/dashboard") suspend fun dashboard(@Header("Authorization") auth: String): Dashboard
    @GET("api/reports/analytics") suspend fun analytics(@Header("Authorization") auth: String): Analytics

    @GET("api/programs") suspend fun programs(@Header("Authorization") auth: String): List<Program>
    @POST("api/programs/{id}/join") suspend fun join(@Header("Authorization") auth: String, @Path("id") id: Int): Message
    @GET("api/categories") suspend fun categories(@Header("Authorization") auth: String): List<Category>
    @GET("api/activities") suspend fun activities(@Header("Authorization") auth: String): List<ActivityItem>
    @GET("api/activities/{id}") suspend fun activity(@Header("Authorization") auth: String, @Path("id") id: Int): ActivityItem
    @Multipart @POST("api/activities") suspend fun submit(
        @Header("Authorization") auth: String,
        @PartMap fields: Map<String, @JvmSuppressWildcards RequestBody>,
        @Part files: List<MultipartBody.Part>
    ): Any
    @GET("api/notifications") suspend fun notifications(@Header("Authorization") auth: String): List<Notice>
    @PATCH("api/notifications/{id}/read") suspend fun markRead(@Header("Authorization") auth: String, @Path("id") id: Int): Message
    @GET("api/achievements") suspend fun achievements(@Header("Authorization") auth: String): List<Achievement>
    @GET("api/profile") suspend fun profile(@Header("Authorization") auth: String): Profile
    @PATCH("api/profile") suspend fun updateProfile(@Header("Authorization") auth: String, @Body body: SemesterRequest): Message

    @POST("api/programs") suspend fun createProgram(@Header("Authorization") auth: String, @Body body: ProgramRequest): Any
    @PUT("api/programs/{id}") suspend fun updateProgram(@Header("Authorization") auth: String, @Path("id") id: Int, @Body body: ProgramRequest): Message
    @GET("api/programs/{id}/participants") suspend fun participants(@Header("Authorization") auth: String, @Path("id") id: Int): List<Participant>
    @POST("api/programs/{id}/achievements") suspend fun award(@Header("Authorization") auth: String, @Path("id") id: Int, @Body body: AwardRequest): Message
    @PATCH("api/activities/{id}/review") suspend fun review(@Header("Authorization") auth: String, @Path("id") id: Int, @Body body: ReviewRequest): Message
    @Streaming @GET("api/activities/files/{id}") suspend fun file(@Header("Authorization") auth: String, @Path("id") id: Int): ResponseBody
    @Streaming @GET("api/reports/export") suspend fun export(@Header("Authorization") auth: String, @QueryMap query: Map<String, String>): ResponseBody
    @GET("api/admin/users") suspend fun users(
        @Header("Authorization") auth: String, @Query("role") role: String, @Query("status") status: String?,
        @Query("branchId") branchId: Int?, @Query("batchYear") batchYear: Int?, @Query("semester") semester: Int?
    ): List<ManagedUser>
    @PATCH("api/admin/users/{id}/status") suspend fun setStatus(@Header("Authorization") auth: String, @Path("id") id: Int, @Body body: StatusRequest): Message
    @GET("api/admin/{kind}") suspend fun items(@Header("Authorization") auth: String, @Path("kind") kind: String): List<NamedItem>
    @POST("api/admin/{kind}") suspend fun addItem(@Header("Authorization") auth: String, @Path("kind") kind: String, @Body body: NameRequest): Any
    @PATCH("api/admin/{kind}/{id}") suspend fun editItem(@Header("Authorization") auth: String, @Path("kind") kind: String, @Path("id") id: Int, @Body body: NameRequest): Message

    companion object {
        val instance: Api by lazy {
            Retrofit.Builder()
                .baseUrl(BuildConfig.API_BASE_URL)
                .client(OkHttpClient.Builder().writeTimeout(90, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build())
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(Api::class.java)
        }
    }
}

fun Throwable.userMessage(): String = when (this) {
    is HttpException -> runCatching { JSONObject(response()!!.errorBody()!!.string()).getString("error") }
        .getOrDefault("Request failed (${code()})")
    is IOException -> "Cannot reach the server. Check your network."
    else -> "Something went wrong"
}
