package com.example.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
    private val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)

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

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(): Result<GpsReading> {
        if (!hasForegroundLocationPermission()) {
            return Result.failure(SecurityException("Location permission not granted by user."))
        }
        return suspendCancellableCoroutine { continuation ->
            val cts = CancellationTokenSource()
            continuation.invokeOnCancellation { cts.cancel() }

            fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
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
                        fusedClient.lastLocation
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
        }
    }

    fun buildOpenInMapsIntent(latitude: Double, longitude: Double, label: String): Intent {
        val encodedLabel = Uri.encode(label)
        val uri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)")
        return Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
