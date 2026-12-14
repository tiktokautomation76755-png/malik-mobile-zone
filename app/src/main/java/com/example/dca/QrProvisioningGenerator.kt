package com.example.dca

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.data.model.QrProvisioningConfig
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

object QrProvisioningGenerator {

    const val DEFAULT_APK_DOWNLOAD_URL = QrProvisioningConfig.DEFAULT_GITHUB_APK_URL
    private const val PLACEHOLDER_CHECKSUM = "CONFIGURE_RELEASE_SHA256_CHECKSUM"

    fun buildAndroidEnterpriseProvisioningJson(
        context: Context,
        customerId: String,
        customerCode: String,
        imei1: String,
        apkDownloadUrl: String,
        wifiSsid: String = "",
        wifiPassword: String = "",
        overrideSignatureChecksum: String = "",
        masterPinHash: String = "",
        shopName: String = "",
        adminPhone: String = "",
        overridePackageChecksum: String = "",
        usePackageChecksum: Boolean = false
    ): String {
        val component = "${context.packageName}/${SmartFinanceDeviceAdminReceiver::class.java.name}"
        val cleanSigOverride = normalizeChecksumToUrlSafeBase64(overrideSignatureChecksum)
        val cleanPkgOverride = normalizeChecksumToUrlSafeBase64(overridePackageChecksum)

        val preferPackageChecksum = usePackageChecksum ||
            (cleanPkgOverride.isNotBlank() && cleanSigOverride.isBlank())

        var resolvedPackageChecksum = ""
        var resolvedSignatureChecksum = ""
        var emitPackageChecksumMode = false

        if (preferPackageChecksum) {
            val candidatePkg = cleanPkgOverride.ifBlank { computeInstalledApkPackageChecksum(context) }
            if (candidatePkg.isNotBlank() && candidatePkg != PLACEHOLDER_CHECKSUM) {
                resolvedPackageChecksum = candidatePkg
                resolvedSignatureChecksum = cleanSigOverride // empty unless caller explicitly passed one
                emitPackageChecksumMode = true
            } else {
                resolvedSignatureChecksum = cleanSigOverride.ifBlank { computePackageSigningChecksum(context) }
            }
        } else {
            resolvedSignatureChecksum = cleanSigOverride.ifBlank { computePackageSigningChecksum(context) }
            resolvedPackageChecksum = cleanPkgOverride
        }

        return buildProvisioningPayloadJson(
            componentName = component,
            signatureChecksum = resolvedSignatureChecksum,
            apkDownloadUrl = apkDownloadUrl,
            customerId = customerId,
            customerCode = customerCode,
            imei1 = imei1,
            wifiSsid = wifiSsid,
            wifiPassword = wifiPassword,
            masterPinHash = masterPinHash,
            shopName = shopName,
            adminPhone = adminPhone,
            packageChecksum = resolvedPackageChecksum,
            usePackageChecksum = emitPackageChecksumMode
        )
    }

    fun buildProvisioningPayloadJson(
        componentName: String,
        signatureChecksum: String,
        apkDownloadUrl: String,
        customerId: String,
        customerCode: String,
        imei1: String,
        wifiSsid: String = "",
        wifiPassword: String = "",
        masterPinHash: String = "",
        shopName: String = "",
        adminPhone: String = "",
        packageChecksum: String = "",
        usePackageChecksum: Boolean = false
    ): String {
        val adminExtras = JSONObject().apply {
            put("customerId", customerId)
            put("customerCode", customerCode)
            put("imei1", imei1)
            put("enrolledVia", "ANDROID_ENTERPRISE_QR")
            if (masterPinHash.isNotBlank()) put("masterPinHash", masterPinHash)
            if (shopName.isNotBlank()) put("shopName", shopName)
            if (adminPhone.isNotBlank()) put("adminPhone", adminPhone)
        }

        val normalizedSig = normalizeChecksumToUrlSafeBase64(signatureChecksum)
        val normalizedPkg = normalizeChecksumToUrlSafeBase64(packageChecksum)

        val payload = JSONObject().apply {
            put("android.app.extra.PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME", componentName)
            if (usePackageChecksum && normalizedPkg.isNotBlank()) {
                put("android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_CHECKSUM", normalizedPkg)
                if (normalizedSig.isNotBlank()) {
                    put("android.app.extra.PROVISIONING_DEVICE_ADMIN_SIGNATURE_CHECKSUM", normalizedSig)
                }
            } else {
                put(
                    "android.app.extra.PROVISIONING_DEVICE_ADMIN_SIGNATURE_CHECKSUM",
                    normalizedSig.ifBlank { PLACEHOLDER_CHECKSUM }
                )
                if (normalizedPkg.isNotBlank()) {
                    put("android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_CHECKSUM", normalizedPkg)
                }
            }
            put(
                "android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_DOWNLOAD_LOCATION",
                apkDownloadUrl.trim().ifBlank { DEFAULT_APK_DOWNLOAD_URL }
            )
            put("android.app.extra.PROVISIONING_LEAVE_ALL_SYSTEM_APPS_ENABLED", true)
            put("android.app.extra.PROVISIONING_SKIP_ENCRYPTION", true)
            put("android.app.extra.PROVISIONING_LOCALE", "en_US")
            put("android.app.extra.PROVISIONING_TIME_ZONE", "Asia/Karachi")
            if (wifiSsid.isNotBlank()) {
                put("android.app.extra.PROVISIONING_WIFI_SSID", wifiSsid.trim())
                if (wifiPassword.isNotBlank()) {
                    put("android.app.extra.PROVISIONING_WIFI_PASSWORD", wifiPassword)
                    put("android.app.extra.PROVISIONING_WIFI_SECURITY_TYPE", "WPA")
                }
            }
            put("android.app.extra.PROVISIONING_ADMIN_EXTRAS_BUNDLE", adminExtras)
        }
        return payload.toString(2)
    }

    fun normalizeChecksumToUrlSafeBase64(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed == PLACEHOLDER_CHECKSUM) return PLACEHOLDER_CHECKSUM

        // Strip common keytool / GitHub release prefixes like "SHA256:" or "sha-256:"
        val withoutPrefix = trimmed
            .replace(Regex("^(?i)sha-?256[:=\\s]*"), "")
            .trim()

        // If input is 64-char hex (with or without colons/spaces), decode hex bytes and encode as URL-safe Base64 without padding
        val hexCandidate = withoutPrefix.replace(":", "").replace(" ", "").replace("-", "")
        if (hexCandidate.length == 64 && hexCandidate.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            val bytes = ByteArray(32)
            for (i in 0 until 32) {
                bytes[i] = hexCandidate.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        }

        // Otherwise normalize standard Base64 (+, /, =) to URL-safe Base64 without padding (-, _)
        return withoutPrefix
            .replace('+', '-')
            .replace('/', '_')
            .trimEnd('=')
            .replace(Regex("\\s+"), "")
    }

    fun generateQrBitmap(content: String, sizePx: Int = 640): ImageBitmap? {
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = bitMatrix.width
            val height = bitMatrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (bitMatrix[x, y]) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt()
                }
            }
            android.graphics.Bitmap.createBitmap(pixels, width, height, android.graphics.Bitmap.Config.ARGB_8888)
                .asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    fun computePackageSigningChecksum(context: Context): String {
        return try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
            } else {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                )
            }
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = pkgInfo.signingInfo
                signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
                    ?: signingInfo?.signingCertificateHistory?.firstOrNull()?.toByteArray()
            } else {
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            } ?: return PLACEHOLDER_CHECKSUM
            val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
            Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        } catch (_: Exception) {
            PLACEHOLDER_CHECKSUM
        }
    }

    fun computeInstalledApkPackageChecksum(context: Context): String {
        return try {
            val sourcePath = context.applicationInfo?.sourceDir ?: return ""
            val apkFile = File(sourcePath)
            if (!apkFile.exists() || !apkFile.isFile || !apkFile.canRead()) return ""
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(apkFile).use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            Base64.encodeToString(digest.digest(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        } catch (_: Exception) {
            ""
        }
    }
}

