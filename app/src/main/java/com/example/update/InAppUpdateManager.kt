package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.model.AppReleaseInfo
import com.example.ui.theme.BlackTitaniumGradient
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ChampagneGoldBright
import com.example.ui.theme.CrispOffWhite
import com.example.ui.theme.GoldBorderStrong
import com.example.ui.theme.GoldHairlineBorder
import com.example.ui.theme.LuxuryEmerald
import com.example.ui.theme.LuxuryGoldButton
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalMidnightBlack
import com.example.ui.theme.SlateMutedText
import com.example.ui.theme.StatusCrimsonAlert
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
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

    suspend fun fetchLatestRelease(
        primaryDb: FirebaseFirestore,
        fallbackDb: FirebaseFirestore? = null
    ): AppReleaseInfo? {
        val databases = listOfNotNull(primaryDb, fallbackDb)
        for (db in databases) {
            try {
                val snap = db.collection("app_config").document("latest_release").get().await()
                if (snap.exists()) {
                    val vCode = (snap.getLong("versionCode") ?: 0L).toInt()
                    val vName = snap.getString("versionName").orEmpty().trim()
                    val url = snap.getString("apkUrl").orEmpty().trim()
                    val notes = snap.getString("releaseNotes").orEmpty().trim()
                    val force = snap.getBoolean("forceUpdate") ?: false
                    val remote = AppReleaseInfo(
                        versionCode = vCode,
                        versionName = vName,
                        apkUrl = url,
                        releaseNotes = notes,
                        forceUpdate = force
                    )
                    if (remote.isUpdateAvailable(BuildConfig.VERSION_CODE)) {
                        return remote
                    }
                    return null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d("InAppUpdateManager", "Skipping OTA check on db instance: ${e.message}")
            }
        }
        return null
    }

    suspend fun publishLatestRelease(
        primaryDb: FirebaseFirestore,
        info: AppReleaseInfo,
        fallbackDb: FirebaseFirestore? = null
    ): Result<Unit> {
        saveLocalReleaseDraft(info)
        val payload = mapOf(
            "versionCode" to info.versionCode,
            "versionName" to info.versionName.trim(),
            "apkUrl" to info.apkUrl.trim(),
            "releaseNotes" to info.releaseNotes.trim(),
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
            forceUpdate = prefs.getBoolean(KEY_FORCE_UPDATE, false)
        )
    }

    private fun saveLocalReleaseDraft(info: AppReleaseInfo) {
        prefs.edit()
            .putInt(KEY_VERSION_CODE, info.versionCode)
            .putString(KEY_VERSION_NAME, info.versionName.trim())
            .putString(KEY_APK_URL, info.apkUrl.trim())
            .putString(KEY_RELEASE_NOTES, info.releaseNotes.trim())
            .putBoolean(KEY_FORCE_UPDATE, info.forceUpdate)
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
        private const val PREFS_NAME = "smf_ota_release_prefs"
        private const val KEY_VERSION_CODE = "ota_version_code"
        private const val KEY_VERSION_NAME = "ota_version_name"
        private const val KEY_APK_URL = "ota_apk_url"
        private const val KEY_RELEASE_NOTES = "ota_release_notes"
        private const val KEY_FORCE_UPDATE = "ota_force_update"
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
        containerColor = Color(0xFF111521),
        titleContentColor = ChampagneGoldBright,
        textContentColor = CrispOffWhite,
        modifier = Modifier.testTag("ota_update_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.SystemUpdate,
                contentDescription = "New Update Available",
                tint = ChampagneGold,
                modifier = Modifier.size(34.dp)
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "New Update Available",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = ChampagneGoldBright
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "v${BuildConfig.VERSION_NAME}  →  v${release.versionName.ifBlank { release.versionCode.toString() }}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                    color = LuxuryEmerald
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = RoyalMidnightBlack,
                    border = BorderStroke(1.dp, GoldHairlineBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(BlackTitaniumGradient)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "RELEASE NOTES",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChampagneGold,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = release.releaseNotes.ifBlank {
                                "Includes stability enhancements, faster installment workflows, and security updates."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = CrispOffWhite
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
                                    color = ChampagneGoldBright
                                )
                                Text(
                                    text = "${downloadState.progressPct}%",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                    color = ChampagneGold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { downloadState.progressPct / 100f },
                                color = ChampagneGold,
                                trackColor = Color(0xFF1E2638),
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
                                    "Update downloaded! Enable 'Install Unknown Apps' for Smart Mobile Finance to complete installation."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = CrispOffWhite,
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
                                color = Color(0xFFFCA5A5),
                                modifier = Modifier.fillMaxWidth().padding(12.dp)
                            )
                        }
                    }
                    OtaDownloadState.Idle -> {
                        Text(
                            text = "Updates in-place over your current app — your signed-in session and records remain intact.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMutedText
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (downloadState) {
                is OtaDownloadState.Downloading -> {
                    Button(
                        onClick = {},
                        enabled = false,
                        colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold.copy(alpha = 0.4f))
                    ) {
                        Text("Downloading ${downloadState.progressPct}%")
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
                        modifier = Modifier.height(48.dp).testTag("ota_install_btn")
                    ) {
                        Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (canInstallPackages) "Install Now" else "Allow Install Permission",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                else -> {
                    LuxuryGoldButton(
                        onClick = onStartDownload,
                        modifier = Modifier.height(48.dp).testTag("ota_update_now_btn")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Update Now", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        dismissButton = {
            if (!release.forceUpdate && downloadState !is OtaDownloadState.Downloading) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.height(48.dp).testTag("ota_dismiss_btn")
                ) {
                    Text("Later", color = SlateMutedText)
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
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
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
                    text = "Publish a signed APK release to trigger the in-app OTA updater popup on customer & shop devices.",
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
                    val cleanUrl = apkUrl.trim()
                    val err = when {
                        vCode <= 0 -> "Enter a valid positive integer Version Code."
                        cleanName.isBlank() -> "Enter a Version Name (e.g. 1.2.0)."
                        !cleanUrl.startsWith("https://", ignoreCase = true) &&
                            !cleanUrl.startsWith("http://", ignoreCase = true) ->
                            "Enter a valid APK URL starting with https:// or http://."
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
                                apkUrl = cleanUrl,
                                releaseNotes = releaseNotes.trim(),
                                forceUpdate = forceUpdate
                            )
                        )
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.height(48.dp).testTag("release_publish_btn")
            ) {
                Text("Publish Release")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !isBusy,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}
