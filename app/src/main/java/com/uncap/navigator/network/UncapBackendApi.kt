package com.uncap.navigator.network

import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

data class HealthResponse(
    val status: String = "",
    @SerializedName("gemini_configured") val geminiConfigured: Boolean = false,
    val mode: String = "demo",
    val version: String = ""
)

data class AnalyzeRequest(
    val url: String,
    val title: String,
    @SerializedName("visible_text") val visibleText: String,
    @SerializedName("button_labels") val buttonLabels: List<String>,
    @SerializedName("enabled_buttons") val enabledButtons: List<String>,
    @SerializedName("timer_text") val timerText: String = "",
    @SerializedName("destination_hint") val destinationHint: String = "",
    val model: String = "gemini-2.0-flash"
)

data class AnalyzeResponse(
    val pageState: String = "MANUAL_REVIEW",
    val timerDetected: Boolean = false,
    val remainingSeconds: Int = 0,
    val continueAvailable: Boolean = false,
    val destinationReached: Boolean = false,
    val confidence: Double = 0.0,
    val recommendedAction: String = "MANUAL_REVIEW",
    val source: String = "local-fixture",
    val tokensUsed: Int = 0,
    val model: String = ""
)

data class ModelsResponse(val models: List<String> = emptyList())

data class UsageResponse(
    @SerializedName("total_requests") val totalRequests: Int = 0,
    @SerializedName("total_tokens") val totalTokens: Int = 0,
    @SerializedName("daily_limit") val dailyLimit: Int = 0
)

interface UncapBackendApi {
    @GET("health")
    suspend fun health(): HealthResponse

    @POST("api/ai/test")
    suspend fun testConnection(@Header("X-API-Token") token: String = ""): HealthResponse

    @POST("api/ai/analyze")
    suspend fun analyze(
        @Body req: AnalyzeRequest,
        @Header("X-API-Token") token: String = ""
    ): AnalyzeResponse

    @GET("api/ai/models")
    suspend fun models(): ModelsResponse

    @GET("api/usage")
    suspend fun usage(): UsageResponse
}

object BackendClientFactory {
    fun create(baseUrl: String): UncapBackendApi {
        val safeBase = baseUrl.trim().trimEnd('/') + "/"
        val ok = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
        return Retrofit.Builder()
            .baseUrl(safeBase)
            .client(ok)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(UncapBackendApi::class.java)
    }
}
