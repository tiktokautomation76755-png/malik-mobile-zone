package com.example.sms

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.FirebaseInitializer
import com.example.data.repository.FinanceRepository
import com.example.dca.DpcLocalPolicyStore
import com.example.notifications.NotificationHelper
import com.example.update.InAppUpdateManager
import com.example.util.SimSmsHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Collections

/**
 * Tier 1 Central SMS Gateway Service (Exclusively for Master App Owner: malikshaheen76755@gmail.com).
 * Listens to Firestore `sms_queue` for PENDING OTP / Portal PIN messages and dispatches them via
 * the Master Owner's device SIM with zero cloud billing. Customer installment reminders are isolated
 * strictly to each Shop Owner's own device SIM / WhatsApp.
 */
class CentralSmsGatewayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var queueListener: ListenerRegistration? = null
    private val processingIds = Collections.synchronizedSet(mutableSetOf<String>())
    private var sentCount = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val ctx = applicationContext
        val firebaseReady = FirebaseInitializer.ensureInitialized(ctx)
        val email = if (firebaseReady) runCatching { Firebase.auth.currentUser?.email }.getOrNull() else null
        val isAuthorizedMaster = InAppUpdateManager.isMasterAppOwner(email)
        val toggleActive = DpcLocalPolicyStore(ctx).isCentralSmsGatewayActive()

        if (!isAuthorizedMaster || !toggleActive) {
            stopCleanly()
            return START_NOT_STICKY
        }

        val notification = NotificationHelper.buildGatewayForegroundNotification(ctx, sentCount)
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
        attachSmsQueueListener()
        return START_STICKY
    }

    private fun attachSmsQueueListener() {
        if (queueListener != null) return
        val db = runCatching { FinanceRepository.createPrimaryFirestore(applicationContext) }.getOrNull()
            ?: runCatching { FirebaseFirestore.getInstance() }.getOrNull()
            ?: return

        queueListener = db.collection("sms_queue")
            .whereEqualTo("status", "PENDING")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Central SMS gateway listener paused: ${error.message}")
                    return@addSnapshotListener
                }
                val docs = snapshot?.documents.orEmpty()
                docs.forEach { doc ->
                    val docId = doc.id
                    if (!processingIds.add(docId)) return@forEach
                    val toPhone = doc.getString("toPhone").orEmpty()
                    val message = doc.getString("message").orEmpty()
                    serviceScope.launch {
                        try {
                            val sendResult = SimSmsHelper.sendDirectSimSms(
                                context = applicationContext,
                                rawPhone = toPhone,
                                message = message
                            )
                            val updateMap = if (sendResult.isSuccess) {
                                sentCount += 1
                                refreshNotification()
                                mapOf(
                                    "status" to "SENT",
                                    "sentAt" to FieldValue.serverTimestamp()
                                )
                            } else {
                                mapOf(
                                    "status" to "FAILED",
                                    "error" to (sendResult.exceptionOrNull()?.message ?: "SIM send failed"),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            }
                            runCatching {
                                db.collection("sms_queue").document(docId).update(updateMap).await()
                            }
                        } finally {
                            processingIds.remove(docId)
                        }
                    }
                }
            }
    }

    private fun refreshNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, NotificationHelper.buildGatewayForegroundNotification(applicationContext, sentCount))
    }

    private fun stopCleanly() {
        queueListener?.remove()
        queueListener = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        queueListener?.remove()
        queueListener = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "CentralSmsGatewaySvc"
        private const val NOTIFICATION_ID = 4119

        fun startIfAuthorized(context: Context, userEmail: String?) {
            val appCtx = context.applicationContext
            if (!InAppUpdateManager.isMasterAppOwner(userEmail)) return
            if (!DpcLocalPolicyStore(appCtx).isCentralSmsGatewayActive()) return
            val intent = Intent(appCtx, CentralSmsGatewayService::class.java)
            runCatching { ContextCompat.startForegroundService(appCtx, intent) }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            runCatching { appCtx.stopService(Intent(appCtx, CentralSmsGatewayService::class.java)) }
        }
    }
}
