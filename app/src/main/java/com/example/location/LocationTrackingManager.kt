package com.example.location

import android.Manifest
import android.annotation.SuppressLint
import android.app.ForegroundServiceStartNotAllowedException
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class GpsReading(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val timestampEpochMs: Long
)

class LocationTrackingManager(private val context: Context) {
    private val appContext = context.applicationContext
    private val fusedClient by lazy {
        runCatching { LocationServices.getFusedLocationProviderClient(appContext) }.getOrNull()
    }

    fun hasForegroundLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasBackgroundLocationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun isDeviceOwnerApp(): Boolean {
        return try {
            val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            dpm?.isDeviceOwnerApp(appContext.packageName) == true
        } catch (_: Exception) {
            false
        }
    }

    fun canStartForegroundLocationService(fromBackground: Boolean = false): Boolean {
        if (!hasForegroundLocationPermission()) return false
        if (!fromBackground) return true
        // Android 12/14/15 enforces strict background FGS launch exemptions for location services.
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasBackgroundLocationPermission() || isDeviceOwnerApp()
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(): Result<GpsReading> {
        if (!hasForegroundLocationPermission()) {
            return Result.failure(SecurityException("Location permission not granted by user."))
        }
        val client = fusedClient
            ?: return Result.failure(IllegalStateException("Location Services unavailable on this device."))
        return suspendCancellableCoroutine { continuation ->
            try {
                val cts = CancellationTokenSource()
                continuation.invokeOnCancellation { cts.cancel() }

                client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                    .addOnSuccessListener { location ->
                        if (location != null) {
                            continuation.resume(
                                Result.success(
                                    GpsReading(
                                        latitude = location.latitude,
                                        longitude = location.longitude,
                                        accuracyMeters = location.accuracy,
                                        timestampEpochMs = System.currentTimeMillis()
                                    )
                                )
                            )
                        } else {
                            client.lastLocation
                                .addOnSuccessListener { last ->
                                    if (last != null) {
                                        continuation.resume(
                                            Result.success(
                                                GpsReading(
                                                    latitude = last.latitude,
                                                    longitude = last.longitude,
                                                    accuracyMeters = last.accuracy,
                                                    timestampEpochMs = System.currentTimeMillis()
                                                )
                                            )
                                        )
                                    } else {
                                        continuation.resume(
                                            Result.failure(IllegalStateException("GPS fix unavailable. Ensure device Location Services are enabled."))
                                        )
                                    }
                                }
                                .addOnFailureListener { err ->
                                    continuation.resume(Result.failure(err))
                                }
                        }
                    }
                    .addOnFailureListener { err ->
                        continuation.resume(Result.failure(err))
                    }
            } catch (e: Exception) {
                if (continuation.isActive) {
                    continuation.resume(Result.failure(e))
                }
            }
        }
    }

    fun buildOpenInMapsIntent(latitude: Double, longitude: Double, label: String): Intent {
        val encodedLabel = Uri.encode(label)
        val uri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)")
        return Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun startForegroundLocationService(fromBackground: Boolean = false): Boolean {
        if (!canStartForegroundLocationService(fromBackground)) {
            Log.d(TAG, "Deferring LocationForegroundService start (fromBackground=$fromBackground, bgPerm=${hasBackgroundLocationPermission()}, deviceOwner=${isDeviceOwnerApp()})")
            return false
        }
        return try {
            val intent = Intent(appContext, LocationForegroundService::class.java)
            ContextCompat.startForegroundService(appContext, intent)
            true
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                Log.w(TAG, "Foreground service start blocked by Android OS background policy: ${e.message}")
            } else {
                Log.w(TAG, "Unable to start LocationForegroundService: ${e.message}")
            }
            false
        }
    }

    fun stopForegroundLocationService() {
        try {
            appContext.stopService(Intent(appContext, LocationForegroundService::class.java))
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "LocationTrackingMgr"
    }
}
