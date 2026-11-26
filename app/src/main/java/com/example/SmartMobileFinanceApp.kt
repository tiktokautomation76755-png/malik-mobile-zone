package com.example

import android.app.Application
import android.content.Context
import android.util.Log
import com.example.notifications.NotificationHelper
import com.example.worker.InstallmentCheckWorker
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

object FirebaseInitializer {
    private const val TAG = "FirebaseInitializer"

    // Exact fallback configuration matching app/google-services.json for com.aistudio.smartmobilefinance.pkzmxq
    const val DEFAULT_APPLICATION_ID = "1:828488113054:android:e27b478a28e28d58a8148f"
    const val DEFAULT_API_KEY = "AIzaSyBQg7DoaXb1Y3jlURi2d7pRWG3UJQElFCI"
    const val DEFAULT_PROJECT_ID = "gen-lang-client-0570330442"
    const val DEFAULT_STORAGE_BUCKET = "gen-lang-client-0570330442.firebasestorage.app"
    const val DEFAULT_GCM_SENDER_ID = "828488113054"
    const val DEFAULT_WEB_CLIENT_ID = "828488113054-atnoc34e1hjt9ds4nn8mgb2nvqjggu83.apps.googleusercontent.com"

    private fun hasDefaultApp(appContext: Context): Boolean {
        return FirebaseApp.getApps(appContext).any { it.name == FirebaseApp.DEFAULT_APP_NAME } ||
            runCatching { FirebaseApp.getInstance() }.getOrNull() != null
    }

    @Synchronized
    fun ensureInitialized(context: Context): Boolean {
        val appContext = context.applicationContext ?: context
        try {
            if (hasDefaultApp(appContext)) {
                return true
            }
            val defaultApp = try {
                FirebaseApp.initializeApp(appContext)
            } catch (_: Exception) {
                null
            }
            if (defaultApp != null || hasDefaultApp(appContext)) {
                return true
            }

            val applicationId = resolveStringResource(appContext, "google_app_id", "firebase_fallback_app_id")
                .ifBlank { DEFAULT_APPLICATION_ID }
            val apiKey = resolveStringResource(appContext, "google_api_key", "firebase_fallback_api_key")
                .ifBlank { DEFAULT_API_KEY }
            val projectId = resolveStringResource(appContext, "project_id", "firebase_fallback_project_id")
                .ifBlank { DEFAULT_PROJECT_ID }
            val storageBucket = resolveStringResource(appContext, "google_storage_bucket", "firebase_fallback_storage_bucket")
                .ifBlank { DEFAULT_STORAGE_BUCKET }
            val senderId = resolveStringResource(appContext, "gcm_defaultSenderId", "firebase_fallback_sender_id")
                .ifBlank { DEFAULT_GCM_SENDER_ID }

            val options = buildFallbackFirebaseOptions(
                applicationId = applicationId,
                apiKey = apiKey,
                projectId = projectId,
                storageBucket = storageBucket,
                senderId = senderId
            )

            FirebaseApp.initializeApp(appContext, options)
            return hasDefaultApp(appContext)
        } catch (e: Exception) {
            Log.e(TAG, "Failed programmatic Firebase initialization: ${e.message}", e)
            return hasDefaultApp(appContext)
        }
    }

    fun getAuthOrNull(context: Context): FirebaseAuth? {
        ensureInitialized(context)
        return runCatching { Firebase.auth }.getOrElse {
            runCatching { FirebaseAuth.getInstance() }.getOrNull()
        }
    }

    internal data class FallbackFirebaseConfig(
        val applicationId: String,
        val apiKey: String,
        val projectId: String,
        val storageBucket: String,
        val senderId: String,
        val webClientId: String
    )

    internal fun fallbackConfig(): FallbackFirebaseConfig = FallbackFirebaseConfig(
        applicationId = DEFAULT_APPLICATION_ID,
        apiKey = DEFAULT_API_KEY,
        projectId = DEFAULT_PROJECT_ID,
        storageBucket = DEFAULT_STORAGE_BUCKET,
        senderId = DEFAULT_GCM_SENDER_ID,
        webClientId = DEFAULT_WEB_CLIENT_ID
    )

    internal fun buildFallbackFirebaseOptions(
        applicationId: String = DEFAULT_APPLICATION_ID,
        apiKey: String = DEFAULT_API_KEY,
        projectId: String = DEFAULT_PROJECT_ID,
        storageBucket: String = DEFAULT_STORAGE_BUCKET,
        senderId: String = DEFAULT_GCM_SENDER_ID
    ): FirebaseOptions {
        val builder = FirebaseOptions.Builder()
            .setApplicationId(applicationId)
            .setApiKey(apiKey)
        if (projectId.isNotBlank()) builder.setProjectId(projectId)
        if (storageBucket.isNotBlank()) builder.setStorageBucket(storageBucket)
        if (senderId.isNotBlank()) builder.setGcmSenderId(senderId)
        return builder.build()
    }

    private fun resolveStringResource(context: Context, primaryName: String, fallbackName: String): String {
        val pkg = context.packageName
        val res = context.resources
        val primaryId = res.getIdentifier(primaryName, "string", pkg)
        if (primaryId != 0) {
            val value = runCatching { context.getString(primaryId).trim() }.getOrNull()
            if (!value.isNullOrBlank()) return value
        }
        val fallbackId = res.getIdentifier(fallbackName, "string", pkg)
        if (fallbackId != 0) {
            val value = runCatching { context.getString(fallbackId).trim() }.getOrNull()
            if (!value.isNullOrBlank()) return value
        }
        return ""
    }
}

class SmartMobileFinanceApp : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            FirebaseInitializer.ensureInitialized(this)
        } catch (e: Exception) {
            Log.e("SmartMobileFinanceApp", "Firebase startup initialization error: ${e.message}", e)
        }
        try {
            NotificationHelper.ensureChannels(this)
        } catch (e: Exception) {
            Log.e("SmartMobileFinanceApp", "Notification channel initialization error: ${e.message}", e)
        }
        try {
            InstallmentCheckWorker.scheduleDailyCheck(this)
        } catch (e: Exception) {
            Log.e("SmartMobileFinanceApp", "WorkManager scheduling error: ${e.message}", e)
        }
    }
}
