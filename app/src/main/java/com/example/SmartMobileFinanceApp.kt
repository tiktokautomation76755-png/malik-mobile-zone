package com.example

import android.app.Application
import android.content.Context
import android.util.Log
import com.example.notifications.NotificationHelper
import com.example.worker.InstallmentCheckWorker
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

object FirebaseInitializer {
    private const val TAG = "FirebaseInitializer"

    @Synchronized
    fun ensureInitialized(context: Context): Boolean {
        val appContext = context.applicationContext ?: context
        try {
            if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                return true
            }
            val defaultApp = try {
                FirebaseApp.initializeApp(appContext)
            } catch (_: Exception) {
                null
            }
            if (defaultApp != null || FirebaseApp.getApps(appContext).isNotEmpty()) {
                return true
            }

            val applicationId = resolveStringResource(appContext, "google_app_id", "firebase_fallback_app_id")
            val apiKey = resolveStringResource(appContext, "google_api_key", "firebase_fallback_api_key")
            val projectId = resolveStringResource(appContext, "project_id", "firebase_fallback_project_id")
            val storageBucket = resolveStringResource(appContext, "google_storage_bucket", "firebase_fallback_storage_bucket")
            val senderId = resolveStringResource(appContext, "gcm_defaultSenderId", "firebase_fallback_sender_id")

            if (applicationId.isBlank() || apiKey.isBlank()) {
                Log.e(TAG, "Firebase fallback configuration missing applicationId or apiKey")
                return false
            }

            val optionsBuilder = FirebaseOptions.Builder()
                .setApplicationId(applicationId)
                .setApiKey(apiKey)

            if (projectId.isNotBlank()) optionsBuilder.setProjectId(projectId)
            if (storageBucket.isNotBlank()) optionsBuilder.setStorageBucket(storageBucket)
            if (senderId.isNotBlank()) optionsBuilder.setGcmSenderId(senderId)

            FirebaseApp.initializeApp(appContext, optionsBuilder.build())
            return FirebaseApp.getApps(appContext).isNotEmpty()
        } catch (e: Exception) {
            Log.e(TAG, "Failed programmatic Firebase initialization: ${e.message}", e)
            return false
        }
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
