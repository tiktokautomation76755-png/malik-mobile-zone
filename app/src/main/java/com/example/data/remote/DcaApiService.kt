package com.example.data.remote

import com.example.BuildConfig
import com.example.data.model.DcaProviderType
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class DcaEnrollRequest(
    val imei1: String,
    val imei2: String? = null,
    val serialNumber: String,
    val customerCode: String,
    val brand: String,
    val model: String,
    val provider: String
)

@JsonClass(generateAdapter = true)
data class DcaCommandRequest(
    val imei1: String,
    val customerCode: String,
    val reason: String,
    val lockMessage: String? = null
)

@JsonClass(generateAdapter = true)
data class DcaApiResponse(
    val success: Boolean = false,
    val deviceId: String? = null,
    val status: String = "",
    val message: String? = null,
    val timestampEpochMs: Long? = null
)

@JsonClass(generateAdapter = true)
data class DcaWebhookPayload(
    val eventType: String = "",
    val imei1: String = "",
    val deviceId: String = "",
    val status: String = "",
    val signature: String = ""
)

interface DcaRemoteApi {
    @POST("v1/devices/enroll")
    suspend fun enrollDevice(
        @Header("Authorization") authHeader: String,
        @Body request: DcaEnrollRequest
    ): Response<DcaApiResponse>

    @POST("v1/devices/{imei}/lock")
    suspend fun lockDevice(
        @Header("Authorization") authHeader: String,
        @Path("imei") imei: String,
        @Body request: DcaCommandRequest
    ): Response<DcaApiResponse>

    @POST("v1/devices/{imei}/unlock")
    suspend fun unlockDevice(
        @Header("Authorization") authHeader: String,
        @Path("imei") imei: String,
        @Body request: DcaCommandRequest
    ): Response<DcaApiResponse>

    @GET("v1/devices/{imei}/status")
    suspend fun getDeviceStatus(
        @Header("Authorization") authHeader: String,
        @Path("imei") imei: String
    ): Response<DcaApiResponse>

    @POST("v1/devices/{imei}/release")
    suspend fun releaseDevice(
        @Header("Authorization") authHeader: String,
        @Path("imei") imei: String,
        @Body request: DcaCommandRequest
    ): Response<DcaApiResponse>
}

sealed interface DcaRemoteResult {
    data class Success(val status: String, val message: String, val externalDeviceId: String?) : DcaRemoteResult
    data class NotConfigured(val reason: String) : DcaRemoteResult
    data class Failure(val httpCode: Int?, val errorMessage: String) : DcaRemoteResult
}

data class DcaProviderProfile(
    val provider: DcaProviderType,
    val name: String,
    val pakistanAvailability: String,
    val brandSupport: String,
    val enrollmentMethods: String,
    val uninstallProtection: String,
    val apiAndWebhooks: String,
    val estimatedPricing: String,
    val minimumRequirements: String
)

object DcaProviderDirectory {
    val providers: List<DcaProviderProfile> = listOf(
        DcaProviderProfile(
            provider = DcaProviderType.ANDROID_DPC_LOCAL,
            name = "Android Enterprise Local DPC (Built-in)",
            pakistanAvailability = "Available across Pakistan (no regional licensing)",
            brandSupport = "All GMS Android 8.0+ devices (best on Pixel, Motorola, Samsung, Transsion GMS)",
            enrollmentMethods = "Factory Reset QR Provisioning (6-tap setup) or Zero-Touch Reseller",
            uninstallProtection = "Real Device Owner setUninstallBlocked(true) + DISALLOW_SAFE_BOOT",
            apiAndWebhooks = "Synced directly via Cloud Firestore real-time commands + DevicePolicyManager",
            estimatedPricing = "Free SDK/API (Google Zero-Touch reseller portal requires partner onboarding)",
            minimumRequirements = "Factory reset before handover + QR setup; no hardware FRP on non-Knox OEMs"
        ),
        DcaProviderProfile(
            provider = DcaProviderType.KNOX_GUARD,
            name = "Samsung Knox Guard",
            pakistanAvailability = "Available in Pakistan via authorized Samsung Enterprise distributors",
            brandSupport = "Samsung Galaxy smartphones & tablets only (Knox 3.2+)",
            enrollmentMethods = "Knox Mobile Enrollment (KME) / IMEI upload by authorized reseller",
            uninstallProtection = "Hardware-backed Knox firmware lock (survives factory reset & flashing)",
            apiAndWebhooks = "REST API (Enroll, Lock, Unlock, Blink, Relinquish/Release) + Webhooks",
            estimatedPricing = "Paid (~USD $4–$6/device license; 30-device developer trial via Knox Portal)",
            minimumRequirements = "Samsung Knox Partner account + reseller IMEI upload + API credentials"
        ),
        DcaProviderProfile(
            provider = DcaProviderType.TRUSTONIC,
            name = "Trustonic Telecoms Platform (TTP)",
            pakistanAvailability = "Available in Pakistan via carrier/fintech enterprise contracts",
            brandSupport = "Samsung, Xiaomi, OPPO, Vivo, Realme, Infinix, Tecno, Motorola (TEE/OEM partners)",
            enrollmentMethods = "Pre-integrated TEE/OEM firmware or Android Enterprise + Zero-Touch",
            uninstallProtection = "TEE hardware-backed lock + persistent re-enrollment on supported OEMs",
            apiAndWebhooks = "Northbound REST API (device lifecycle, lock/unlock, status, release) + Webhooks",
            estimatedPricing = "Paid Enterprise SaaS (custom per-device volume pricing)",
            minimumRequirements = "Commercial Trustonic contract + backend API relay (OAuth2/API Key)"
        ),
        DcaProviderProfile(
            provider = DcaProviderType.NUOVOPAY,
            name = "NuovoPay (Promobi Technologies)",
            pakistanAvailability = "Available in Pakistan & South Asia for smartphone financing",
            brandSupport = "Multi-OEM Android (strongest on Samsung KME, Xiaomi/Transsion Android Enterprise)",
            enrollmentMethods = "QR Code, Zero-Touch, Samsung KME, ROM-assisted OEM enrollment",
            uninstallProtection = "Device Owner uninstall lock + OEM KME/Zero-Touch re-enrollment",
            apiAndWebhooks = "REST API (Add/Lock/Unlock/Release Device, Status) + Payment Webhooks",
            estimatedPricing = "Paid SaaS (per-device monthly/annual financing license)",
            minimumRequirements = "NuovoPay merchant account + API Key stored in backend/Secrets"
        )
    )
}

class DcaExternalGateway {
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        })
        .build()

    fun isConfigured(overrideBaseUrl: String? = null): Boolean {
        val url = resolveBaseUrl(overrideBaseUrl)
        val key = resolveApiKey()
        return url.startsWith("https://") && key.isNotBlank()
    }

    private fun resolveBaseUrl(overrideBaseUrl: String?): String {
        val raw = (overrideBaseUrl?.takeIf { it.isNotBlank() } ?: BuildConfig.DCA_API_BASE_URL).trim()
        return if (raw == "YOUR_DCA_API_BASE_URL") "" else raw
    }

    private fun resolveApiKey(): String {
        val raw = BuildConfig.DCA_API_KEY.trim()
        return if (raw == "YOUR_DCA_API_KEY") "" else raw
    }

    private fun buildService(baseUrl: String): DcaRemoteApi {
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(DcaRemoteApi::class.java)
    }

    suspend fun dispatchEnroll(
        overrideBaseUrl: String?,
        request: DcaEnrollRequest
    ): DcaRemoteResult = executeCall(overrideBaseUrl) { service, auth ->
        service.enrollDevice(auth, request)
    }

    suspend fun dispatchLock(
        overrideBaseUrl: String?,
        imei1: String,
        request: DcaCommandRequest
    ): DcaRemoteResult = executeCall(overrideBaseUrl) { service, auth ->
        service.lockDevice(auth, imei1, request)
    }

    suspend fun dispatchUnlock(
        overrideBaseUrl: String?,
        imei1: String,
        request: DcaCommandRequest
    ): DcaRemoteResult = executeCall(overrideBaseUrl) { service, auth ->
        service.unlockDevice(auth, imei1, request)
    }

    suspend fun fetchStatus(
        overrideBaseUrl: String?,
        imei1: String
    ): DcaRemoteResult = executeCall(overrideBaseUrl) { service, auth ->
        service.getDeviceStatus(auth, imei1)
    }

    suspend fun dispatchRelease(
        overrideBaseUrl: String?,
        imei1: String,
        request: DcaCommandRequest
    ): DcaRemoteResult = executeCall(overrideBaseUrl) { service, auth ->
        service.releaseDevice(auth, imei1, request)
    }

    private suspend fun executeCall(
        overrideBaseUrl: String?,
        block: suspend (DcaRemoteApi, String) -> Response<DcaApiResponse>
    ): DcaRemoteResult {
        val baseUrl = resolveBaseUrl(overrideBaseUrl)
        val apiKey = resolveApiKey()
        if (!baseUrl.startsWith("https://") || apiKey.isBlank()) {
            return DcaRemoteResult.NotConfigured(
                "External DCA API credentials are not configured. Set DCA_API_BASE_URL (https://...) and DCA_API_KEY in AI Studio Secrets, or use built-in Android Enterprise Local DPC."
            )
        }
        return try {
            val service = buildService(baseUrl)
            val response = block(service, "Bearer $apiKey")
            val body = response.body()
            if (response.isSuccessful && body != null) {
                DcaRemoteResult.Success(
                    status = body.status.ifBlank { "OK" },
                    message = body.message ?: "Command accepted by DCA provider.",
                    externalDeviceId = body.deviceId
                )
            } else {
                DcaRemoteResult.Failure(
                    httpCode = response.code(),
                    errorMessage = response.errorBody()?.string()?.take(200)
                        ?: "HTTP ${response.code()} from DCA provider"
                )
            }
        } catch (e: Exception) {
            DcaRemoteResult.Failure(null, e.localizedMessage ?: "Network error contacting DCA provider")
        }
    }
}
