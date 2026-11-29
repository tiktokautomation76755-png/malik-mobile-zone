package com.example.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.model.AppReleaseInfo
import com.example.ui.theme.CobaltBrightBlue
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LuxuryEmerald
import com.example.ui.theme.LuxuryGoldButton
import com.example.ui.theme.MidnightSlate
import com.example.ui.theme.MutedSlateDark
import com.example.ui.theme.NeoBankSansFontFamily
import com.example.ui.theme.PlatinumWhite
import com.example.ui.theme.RoyalCobaltBlue
import com.example.ui.theme.SlateBorderDark
import com.example.ui.theme.SlateCardGradient
import com.example.ui.theme.StatusCrimsonAlert
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.tasks.await
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

sealed interface OtaDownloadState {
    data object Idle : OtaDownloadState
    data class Downloading(
        val progressPct: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : OtaDownloadState
    data class ReadyToInstall(val apkFile: File) : OtaDownloadState
    data class Error(val message: String) : OtaDownloadState
}

class InAppUpdateManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun fetchRemoteReleaseMetadata(
        primaryDb: FirebaseFirestore,
        fallbackDb: FirebaseFirestore? = null
    ): AppReleaseInfo? {
        val databases = listOfNotNull(primaryDb, fallbackDb)
        for (db in databases) {
            try {
                val snap = db.collection("app_config").document("latest_release").get().await()
                if (snap.exists()) {
                    val vCode = (snap.getLong("latestVersionCode")
                        ?: snap.getLong("versionCode")
                        ?: 0L).toInt()
                    val vName = (snap.getString("latestVersionName")
                        ?: snap.getString("versionName"))
                        .orEmpty()
                        .trim()
                    val apkUrl = (snap.getString("apkDownloadUrl")
                        ?: snap.getString("apkUrl"))
                        .orEmpty()
                        .trim()
                    val playStoreUrl = snap.getString("playStoreUrl").orEmpty().trim()
                    val notes = snap.getString("releaseNotes").orEmpty().trim()
                    val force = snap.getBoolean("isForceUpdate")
                        ?: snap.getBoolean("forceUpdate")
                        ?: false
                    val checksum = snap.getString("apkChecksum").orEmpty().trim()
                    val remote = AppReleaseInfo(
                        versionCode = vCode,
                        versionName = vName,
                        apkUrl = apkUrl,
                        releaseNotes = notes,
                        forceUpdate = force,
                        playStoreUrl = playStoreUrl,
                        apkChecksum = checksum
                    )
                    saveLocalReleaseDraft(remote)
                    return remote
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d("InAppUpdateManager", "Skipping OTA check on db instance: ${e.message}")
            }
        }
        return null
    }

    suspend fun fetchLatestRelease(
        primaryDb: FirebaseFirestore,
        fallbackDb: FirebaseFirestore? = null
    ): AppReleaseInfo? {
        val remote = fetchRemoteReleaseMetadata(primaryDb, fallbackDb) ?: return null
        return if (remote.isUpdateAvailable(BuildConfig.VERSION_CODE)) remote else null
    }

    suspend fun publishLatestRelease(
        primaryDb: FirebaseFirestore,
        info: AppReleaseInfo,
        fallbackDb: FirebaseFirestore? = null
    ): Result<Unit> {
        saveLocalReleaseDraft(info)
        val payload = mapOf(
            // Canonical schema keys
            "latestVersionCode" to info.versionCode,
            "latestVersionName" to info.versionName.trim(),
            "apkDownloadUrl" to info.apkUrl.trim(),
            "playStoreUrl" to info.playStoreUrl.trim(),
            "releaseNotes" to info.releaseNotes.trim(),
            "isForceUpdate" to info.forceUpdate,
            "apkChecksum" to info.apkChecksum.trim(),
            // Backward-compatible keys
            "versionCode" to info.versionCode,
            "versionName" to info.versionName.trim(),
            "apkUrl" to info.apkUrl.trim(),
            "forceUpdate" to info.forceUpdate,
            "updatedAtEpochMs" to System.currentTimeMillis()
        )
        var lastError: Exception? = null
        val databases = listOfNotNull(primaryDb, fallbackDb)
        for (db in databases) {
            try {
                db.collection("app_config").document("latest_release")
                    .set(payload, SetOptions.merge())
                    .await()
                return Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        return Result.failure(
            lastError ?: IllegalStateException("Could not publish OTA release metadata to Firestore.")
        )
    }

    fun getLocalReleaseDraft(): AppReleaseInfo {
        return AppReleaseInfo(
            versionCode = prefs.getInt(KEY_VERSION_CODE, BuildConfig.VERSION_CODE + 1),
            versionName = prefs.getString(KEY_VERSION_NAME, "1.2.0").orEmpty(),
            apkUrl = prefs.getString(KEY_APK_URL, "").orEmpty(),
            releaseNotes = prefs.getString(
                KEY_RELEASE_NOTES,
                "Performance improvements, stability fixes, and installment tools."
            ).orEmpty(),
            forceUpdate = prefs.getBoolean(KEY_FORCE_UPDATE, false),
            playStoreUrl = prefs.getString(KEY_PLAY_STORE_URL, "").orEmpty(),
            apkChecksum = prefs.getString(KEY_APK_CHECKSUM, "").orEmpty()
        )
    }

    private fun saveLocalReleaseDraft(info: AppReleaseInfo) {
        prefs.edit()
            .putInt(KEY_VERSION_CODE, info.versionCode)
            .putString(KEY_VERSION_NAME, info.versionName.trim())
            .putString(KEY_APK_URL, info.apkUrl.trim())
            .putString(KEY_RELEASE_NOTES, info.releaseNotes.trim())
            .putBoolean(KEY_FORCE_UPDATE, info.forceUpdate)
            .putString(KEY_PLAY_STORE_URL, info.playStoreUrl.trim())
            .putString(KEY_APK_CHECKSUM, info.apkChecksum.trim())
            .apply()
    }

    fun downloadApk(apkUrl: String): Flow<OtaDownloadState> = flow {
        val cleanUrl = apkUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true) &&
            !cleanUrl.startsWith("http://", ignoreCase = true)
        ) {
            emit(OtaDownloadState.Error("Invalid APK download URL. Must start with https:// or http://."))
            return@flow
        }

        emit(OtaDownloadState.Downloading(progressPct = 0, downloadedBytes = 0L, totalBytes = 0L))

        val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        val tempFile = File(updatesDir, "smart_mobile_finance_update.apk.part")
        val targetFile = File(updatesDir, "smart_mobile_finance_update.apk")
        if (tempFile.exists()) tempFile.delete()

        try {
            val request = Request.Builder().url(cleanUrl).build()
            okHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emit(OtaDownloadState.Error("Download failed (HTTP ${response.code}). Check APK URL."))
                    return@flow
                }
                val body = response.body
                if (body == null) {
                    emit(OtaDownloadState.Error("Empty APK download response."))
                    return@flow
                }
                val totalBytes = body.contentLength()
                var downloaded = 0L
                var lastPct = -1

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val pct = if (totalBytes > 0L) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                ((downloaded / 65_536L).toInt() % 95).coerceAtLeast(5)
                            }
                            if (pct != lastPct) {
                                lastPct = pct
                                emit(OtaDownloadState.Downloading(pct, downloaded, totalBytes))
                            }
                        }
                        output.flush()
                    }
                }
                if (downloaded <= 0L) {
                    emit(OtaDownloadState.Error("Downloaded APK file is empty."))
                    return@flow
                }
                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
                emit(OtaDownloadState.Downloading(100, downloaded, totalBytes.coerceAtLeast(downloaded)))
                emit(OtaDownloadState.ReadyToInstall(targetFile))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("InAppUpdateManager", "APK download failed", e)
            emit(OtaDownloadState.Error(e.localizedMessage ?: "Network error while downloading update."))
        }
    }.flowOn(Dispatchers.IO)

    fun downloadApkWithSystemManager(apkUrl: String): Flow<OtaDownloadState> = flow {
        val cleanUrl = apkUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true) &&
            !cleanUrl.startsWith("http://", ignoreCase = true)
        ) {
            emit(OtaDownloadState.Error("Invalid APK download URL. Must start with https:// or http://."))
            return@flow
        }

        val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        val externalDownloadsDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (dm == null || externalDownloadsDir == null) {
            emitAll(downloadApk(cleanUrl))
            return@flow
        }

        val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        val cachedTarget = File(updatesDir, "smart_mobile_finance_update.apk")
        val dmFileName = "smart_mobile_finance_update_${System.currentTimeMillis()}.apk"
        val dmFile = File(externalDownloadsDir, dmFileName)
        if (dmFile.exists()) dmFile.delete()

        val downloadId: Long = try {
            val request = DownloadManager.Request(Uri.parse(cleanUrl))
                .setTitle("Smart Mobile Finance Update")
                .setDescription("Downloading verified application update...")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationInExternalFilesDir(appContext, Environment.DIRECTORY_DOWNLOADS, dmFileName)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)
            dm.enqueue(request)
        } catch (e: Exception) {
            Log.w("InAppUpdateManager", "DownloadManager enqueue failed, using direct stream", e)
            emitAll(downloadApk(cleanUrl))
            return@flow
        }

        emit(OtaDownloadState.Downloading(progressPct = 0, downloadedBytes = 0L, totalBytes = 0L))
        var completed = false
        var lastPct = -1
        while (!completed) {
            val query = DownloadManager.Query().setFilterById(downloadId)
            val cursor = dm.query(query)
            var status = DownloadManager.STATUS_RUNNING
            var downloaded = 0L
            var total = 0L
            cursor?.use { c ->
                if (c.moveToFirst()) {
                    val statusIdx = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    val dlIdx = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    val totalIdx = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                    if (statusIdx >= 0) status = c.getInt(statusIdx)
                    if (dlIdx >= 0) downloaded = c.getLong(dlIdx)
                    if (totalIdx >= 0) total = c.getLong(totalIdx)
                } else {
                    status = DownloadManager.STATUS_FAILED
                }
            }

            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    completed = true
                    if (dmFile.exists() && dmFile.length() > 0L) {
                        if (cachedTarget.exists()) cachedTarget.delete()
                        dmFile.copyTo(cachedTarget, overwrite = true)
                        emit(OtaDownloadState.Downloading(100, dmFile.length(), dmFile.length()))
                        emit(OtaDownloadState.ReadyToInstall(cachedTarget))
                    } else {
                        emitAll(downloadApk(cleanUrl))
                    }
                }
                DownloadManager.STATUS_FAILED -> {
                    completed = true
                    emitAll(downloadApk(cleanUrl))
                }
                else -> {
                    val pct = if (total > 0L) {
                        ((downloaded * 100L) / total).toInt().coerceIn(0, 99)
                    } else {
                        ((downloaded / 65_536L).toInt() % 90).coerceAtLeast(5)
                    }
                    if (pct != lastPct) {
                        lastPct = pct
                        emit(OtaDownloadState.Downloading(pct, downloaded, total))
                    }
                    delay(350L)
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    fun buildPlayStoreIntent(playStoreUrl: String): Intent {
        val clean = playStoreUrl.trim()
        return Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildUnknownSourcesSettingsIntent(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${appContext.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun installApk(apkFile: File): Result<Unit> {
        return try {
            if (!apkFile.exists()) {
                return Result.failure(IllegalStateException("Downloaded APK file missing."))
            }
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        const val MASTER_APP_OWNER_EMAIL = "malikshaheen76755@gmail.com"

        fun isMasterAppOwner(email: String?): Boolean =
            email?.trim().equals(MASTER_APP_OWNER_EMAIL, ignoreCase = true)

        private const val PREFS_NAME = "smf_ota_release_prefs"
        private const val KEY_VERSION_CODE = "ota_version_code"
        private const val KEY_VERSION_NAME = "ota_version_name"
        private const val KEY_APK_URL = "ota_apk_url"
        private const val KEY_RELEASE_NOTES = "ota_release_notes"
        private const val KEY_FORCE_UPDATE = "ota_force_update"
        private const val KEY_PLAY_STORE_URL = "ota_play_store_url"
        private const val KEY_APK_CHECKSUM = "ota_apk_checksum"
    }
}

@Composable
fun OtaUpdateDialog(
    release: AppReleaseInfo,
    downloadState: OtaDownloadState,
    canInstallPackages: Boolean,
    onStartDownload: () -> Unit,
    onRequestInstallPermission: () -> Unit,
    onInstallApk: (File) -> Unit,
    onOpenPlayStore: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {
            if (!release.forceUpdate && downloadState !is OtaDownloadState.Downloading) {
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !release.forceUpdate,
            dismissOnClickOutside = !release.forceUpdate
        ),
        containerColor = MidnightSlate,
        titleContentColor = PlatinumWhite,
        textContentColor = PlatinumWhite,
        modifier = Modifier.testTag("ota_update_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.SystemUpdate,
                contentDescription = "New Update Available",
                tint = CobaltBrightBlue,
                modifier = Modifier.size(34.dp)
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "New Update Available",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = PlatinumWhite
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "v${BuildConfig.VERSION_NAME}  →  v${release.versionName.ifBlank { release.versionCode.toString() }}",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = NeoBankSansFontFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    color = ElectricCyan
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DeepSpaceNavy,
                    border = BorderStroke(1.dp, SlateBorderDark)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SlateCardGradient)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "WHAT'S NEW",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = release.releaseNotes.ifBlank {
                                "Includes stability enhancements, faster installment workflows, and security updates."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = PlatinumWhite
                        )
                    }
                }

                when (downloadState) {
                    is OtaDownloadState.Downloading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Downloading Update...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PlatinumWhite
                                )
                                Text(
                                    text = "${downloadState.progressPct}%",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = NeoBankSansFontFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { downloadState.progressPct / 100f },
                                color = CobaltBrightBlue,
                                trackColor = Color(0xFF1E293B),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .testTag("ota_download_progress")
                            )
                        }
                    }
                    is OtaDownloadState.ReadyToInstall -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LuxuryEmerald.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, LuxuryEmerald.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = if (canInstallPackages) {
                                    "Update downloaded (100%). Tap Install Now to upgrade in-place without losing data."
                                } else {
                                    "Update downloaded! Allow 'Install Unknown Apps' for Smart Mobile Finance to finish upgrading."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = PlatinumWhite,
                                modifier = Modifier.fillMaxWidth().padding(12.dp)
                            )
                        }
                    }
                    is OtaDownloadState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = StatusCrimsonAlert.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, StatusCrimsonAlert.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = downloadState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFDA4AF),
                                modifier = Modifier.fillMaxWidth().padding(12.dp)
                            )
                        }
                    }
                    OtaDownloadState.Idle -> {
                        Text(
                            text = "Updates in-place over your current app — your signed-in session and records remain intact.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlateDark
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (release.hasValidPlayStoreUrl() && downloadState !is OtaDownloadState.Downloading) {
                    OutlinedButton(
                        onClick = { onOpenPlayStore(release.playStoreUrl.trim()) },
                        border = BorderStroke(1.dp, CobaltBrightBlue),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ota_play_store_btn")
                    ) {
                        Icon(Icons.Default.Shop, contentDescription = null, modifier = Modifier.size(16.dp), tint = ElectricCyan)
                        Spacer(Modifier.width(6.dp))
                        Text("Play Store", color = PlatinumWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                when (downloadState) {
                    is OtaDownloadState.Downloading -> {
                        Button(
                            onClick = {},
                            enabled = false,
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalCobaltBlue.copy(alpha = 0.45f)),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Downloading ${downloadState.progressPct}%", maxLines = 1)
                        }
                    }
                    is OtaDownloadState.ReadyToInstall -> {
                        LuxuryGoldButton(
                            onClick = {
                                if (canInstallPackages) {
                                    onInstallApk(downloadState.apkFile)
                                } else {
                                    onRequestInstallPermission()
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("ota_install_btn")
                        ) {
                            Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (canInstallPackages) "Install Now" else "Allow Install",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    else -> {
                        if (release.hasValidApkUrl()) {
                            LuxuryGoldButton(
                                onClick = onStartDownload,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("ota_update_now_btn")
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Update Now", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (!release.forceUpdate && downloadState !is OtaDownloadState.Downloading) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("ota_dismiss_btn")
                ) {
                    Text("Later", color = MutedSlateDark, maxLines = 1)
                }
            }
        }
    )
}

@Composable
fun ReleaseManagerDialog(
    initialRelease: AppReleaseInfo,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onPublishRelease: (AppReleaseInfo) -> Unit
) {
    var versionCodeText by remember(initialRelease) {
        mutableStateOf(initialRelease.versionCode.coerceAtLeast(BuildConfig.VERSION_CODE + 1).toString())
    }
    var versionName by remember(initialRelease) {
        mutableStateOf(initialRelease.versionName.ifBlank { "1.2.0" })
    }
    var apkUrl by remember(initialRelease) { mutableStateOf(initialRelease.apkUrl) }
    var playStoreUrl by remember(initialRelease) { mutableStateOf(initialRelease.playStoreUrl) }
    var apkChecksum by remember(initialRelease) { mutableStateOf(initialRelease.apkChecksum) }
    var releaseNotes by remember(initialRelease) { mutableStateOf(initialRelease.releaseNotes) }
    var forceUpdate by remember(initialRelease) { mutableStateOf(initialRelease.forceUpdate) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        modifier = Modifier.testTag("release_manager_dialog"),
        icon = {
            Icon(Icons.Default.NewReleases, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        },
        title = {
            Column {
                Text("App Updates & Release Manager", fontWeight = FontWeight.Bold)
                Text(
                    text = "Installed Build: v${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = NeoBankSansFontFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Publish the official signed APK release for in-app updates and automatic QR provisioning links.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = versionCodeText,
                        onValueChange = { versionCodeText = it.filter(Char::isDigit) },
                        label = { Text("Version Code *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("release_version_code_input")
                    )
                    OutlinedTextField(
                        value = versionName,
                        onValueChange = { versionName = it },
                        label = { Text("Version Name *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("release_version_name_input")
                    )
                }
                OutlinedTextField(
                    value = apkUrl,
                    onValueChange = { apkUrl = it },
                    label = { Text("Direct Signed APK URL (HTTPS) *") },
                    placeholder = { Text("https://.../app-release.apk") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("release_apk_url_input")
                )
                OutlinedTextField(
                    value = playStoreUrl,
                    onValueChange = { playStoreUrl = it },
                    label = { Text("Google Play Store Link (Optional)") },
                    placeholder = { Text("https://play.google.com/store/apps/details?id=...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("release_play_store_url_input")
                )
                OutlinedTextField(
                    value = apkChecksum,
                    onValueChange = { apkChecksum = it },
                    label = { Text("Signing Checksum (Optional for QR)") },
                    placeholder = { Text("Auto-detected from app signing key if blank") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("release_apk_checksum_input")
                )
                OutlinedTextField(
                    value = releaseNotes,
                    onValueChange = { releaseNotes = it },
                    label = { Text("Release Notes") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("release_notes_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = forceUpdate,
                        onCheckedChange = { forceUpdate = it },
                        modifier = Modifier.testTag("release_force_update_checkbox")
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Force Update (prevent dismissing popup until upgraded)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                errorMsg?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val vCode = versionCodeText.toIntOrNull() ?: 0
                    val cleanName = versionName.trim()
                    val cleanApkUrl = apkUrl.trim()
                    val cleanPlayUrl = playStoreUrl.trim()
                    val hasValidApk = cleanApkUrl.startsWith("https://", ignoreCase = true) ||
                        cleanApkUrl.startsWith("http://", ignoreCase = true)
                    val hasValidPlay = cleanPlayUrl.startsWith("https://", ignoreCase = true) ||
                        cleanPlayUrl.startsWith("http://", ignoreCase = true) ||
                        cleanPlayUrl.startsWith("market://", ignoreCase = true)
                    val err = when {
                        vCode <= 0 -> "Enter a valid positive integer Version Code."
                        cleanName.isBlank() -> "Enter a Version Name (e.g. 1.2.0)."
                        !hasValidApk && !hasValidPlay ->
                            "Enter a valid APK URL or Google Play Store link."
                        cleanApkUrl.isNotBlank() && !hasValidApk ->
                            "APK URL must start with https:// or http://."
                        else -> null
                    }
                    if (err != null) {
                        errorMsg = err
                    } else {
                        errorMsg = null
                        onPublishRelease(
                            AppReleaseInfo(
                                versionCode = vCode,
                                versionName = cleanName,
                                apkUrl = cleanApkUrl,
                                releaseNotes = releaseNotes.trim(),
                                forceUpdate = forceUpdate,
                                playStoreUrl = cleanPlayUrl,
                                apkChecksum = apkChecksum.trim()
                            )
                        )
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.heightIn(min = 48.dp).testTag("release_publish_btn")
            ) {
                Text("Publish Release", maxLines = 1)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !isBusy,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", maxLines = 1)
            }
        }
    )
}
