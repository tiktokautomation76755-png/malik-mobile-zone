package com.example.dca

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject
import java.security.MessageDigest

object QrProvisioningGenerator {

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
        adminPhone: String = ""
    ): String {
        val component = "${context.packageName}/${SmartFinanceDeviceAdminReceiver::class.java.name}"
        val signatureChecksum = overrideSignatureChecksum.trim()
            .ifBlank { computePackageSigningChecksum(context) }

        return buildProvisioningPayloadJson(
            componentName = component,
            signatureChecksum = signatureChecksum,
            apkDownloadUrl = apkDownloadUrl,
            customerId = customerId,
            customerCode = customerCode,
            imei1 = imei1,
            wifiSsid = wifiSsid,
            wifiPassword = wifiPassword,
            masterPinHash = masterPinHash,
            shopName = shopName,
            adminPhone = adminPhone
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
        adminPhone: String = ""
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

        val payload = JSONObject().apply {
            put("android.app.extra.PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME", componentName)
            put("android.app.extra.PROVISIONING_DEVICE_ADMIN_SIGNATURE_CHECKSUM", signatureChecksum)
            put(
                "android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_DOWNLOAD_LOCATION",
                apkDownloadUrl.ifBlank { "https://your-domain.pk/downloads/smart-mobile-finance.apk" }
            )
            put("android.app.extra.PROVISIONING_LEAVE_ALL_SYSTEM_APPS_ENABLED", true)
            put("android.app.extra.PROVISIONING_SKIP_ENCRYPTION", false)
            put("android.app.extra.PROVISIONING_LOCALE", "en_US")
            put("android.app.extra.PROVISIONING_TIME_ZONE", "Asia/Karachi")
            if (wifiSsid.isNotBlank()) {
                put("android.app.extra.PROVISIONING_WIFI_SSID", wifiSsid)
                if (wifiPassword.isNotBlank()) {
                    put("android.app.extra.PROVISIONING_WIFI_PASSWORD", wifiPassword)
                    put("android.app.extra.PROVISIONING_WIFI_SECURITY_TYPE", "WPA")
                }
            }
            put("android.app.extra.PROVISIONING_ADMIN_EXTRAS_BUNDLE", adminExtras)
        }
        return payload.toString(2)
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
                    pixels[offset + x] = if (bitMatrix[x, y]) 0xFF0B3B2E.toInt() else 0xFFFFFFFF.toInt()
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
                pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            } ?: return "CONFIGURE_RELEASE_SHA256_CHECKSUM"
            val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
            Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        } catch (_: Exception) {
            "CONFIGURE_RELEASE_SHA256_CHECKSUM"
        }
    }
}
