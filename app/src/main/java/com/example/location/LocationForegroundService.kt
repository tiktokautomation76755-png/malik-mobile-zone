package com.example.location

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ServiceCompat
import com.example.data.model.DeviceLockStatus
import com.example.data.repository.FinanceRepository
import com.example.dca.DpcLocalPolicyStore
import com.example.notifications.NotificationHelper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LocationForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var policyStore: DpcLocalPolicyStore
    private lateinit var repository: FinanceRepository
    private lateinit var locationManager: LocationTrackingManager

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            val snapshot = policyStore.readSnapshot()
            val currentUser = Firebase.auth.currentUser
            if (!snapshot.gpsConsentGranted ||
                snapshot.deviceLockStatus == DeviceLockStatus.RELEASED.name ||
                currentUser == null ||
                snapshot.customerId.isBlank()
            ) {
                stopSelf()
                return
            }

            serviceScope.launch {
                repository.updateCustomerGpsHeartbeat(
                    customerId = snapshot.customerId,
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracyMeters = location.accuracy
                ).onFailure { err ->
                    Log.w(TAG, "GPS heartbeat update skipped: ${err.message}")
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        policyStore = DpcLocalPolicyStore(applicationContext)
        repository = FinanceRepository(applicationContext)
        locationManager = LocationTrackingManager(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val snapshot = policyStore.readSnapshot()
        if (!snapshot.gpsConsentGranted ||
            snapshot.deviceLockStatus == DeviceLockStatus.RELEASED.name ||
            !locationManager.hasForegroundLocationPermission()
        ) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = NotificationHelper.buildLocationForegroundNotification(
            context = this,
            shopName = snapshot.shopName
        )
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to enter foreground for location service: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }

        startLocationUpdates()
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (!locationManager.hasForegroundLocationPermission()) {
            stopSelf()
            return
        }
        val request = LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 180_000L)
            .setMinUpdateIntervalMillis(60_000L)
            .setMinUpdateDistanceMeters(25f)
            .build()
        try {
            fusedClient.removeLocationUpdates(locationCallback)
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            Log.e(TAG, "Location permission revoked: ${e.message}")
            stopSelf()
        }
    }

    override fun onDestroy() {
        try {
            fusedClient.removeLocationUpdates(locationCallback)
        } catch (_: Exception) {
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "LocationFgService"
        private const val NOTIFICATION_ID = 3001
    }
}
