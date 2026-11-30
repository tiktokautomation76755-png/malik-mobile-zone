package com.example.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.example.data.model.InstallmentCalculator
import java.net.URLEncoder
import kotlin.random.Random

/**
 * Dispatches 100% free device-SIM SMS messages (OTP, Customer Portal PIN, and Khata reminders)
 * with zero external SMS gateway or cloud billing dependencies, plus a 1-tap WhatsApp fallback.
 */
object SimSmsHelper {

    fun generateSixDigitOtp(): String = Random.nextInt(100_000, 1_000_000).toString()

    fun hasSendSmsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun normalizePhoneForSms(rawPhone: String): String {
        val cleaned = rawPhone.trim().filter { it.isDigit() || it == '+' }
        if (cleaned.isBlank()) return ""
        return when {
            cleaned.startsWith("+") -> cleaned
            cleaned.startsWith("03") && cleaned.length == 11 -> "+92${cleaned.drop(1)}"
            cleaned.startsWith("92") && cleaned.length >= 12 -> "+$cleaned"
            else -> cleaned
        }
    }

    fun normalizePhoneForWhatsApp(rawPhone: String): String {
        val digits = rawPhone.filter(Char::isDigit)
        return when {
            digits.startsWith("03") && digits.length == 11 -> "92${digits.drop(1)}"
            digits.startsWith("0") && digits.length >= 10 -> "92${digits.drop(1)}"
            else -> digits
        }
    }

    fun buildOtpVerificationSms(shopName: String, otpCode: String): String {
        val cleanShop = shopName.ifBlank { "Smart Mobile Finance" }
        return "$cleanShop: Your verification OTP is $otpCode. Do not share this code with anyone."
    }

    fun buildCustomerWelcomeSms(
        shopName: String,
        customerName: String,
        customerCode: String,
        mobile: String,
        pinOrPassword: String,
        monthlyEmiPkr: Long,
        firstDueDateLabel: String
    ): String {
        val cleanShop = shopName.ifBlank { "Smart Mobile Finance" }
        val emiFormatted = InstallmentCalculator.formatPkr(monthlyEmiPkr)
        return buildString {
            append("$cleanShop\n")
            append("Assalam-o-Alaikum $customerName,\n")
            append("Aapka khata ($customerCode) active ho gaya hai.\n")
            append("Login Mobile: $mobile\n")
            append("Portal PIN: $pinOrPassword\n")
            append("Monthly Qist: $emiFormatted\n")
            append("First Due Date: $firstDueDateLabel")
        }
    }

    fun buildKhataReminderSms(
        shopName: String,
        customerName: String,
        remainingPkr: Long,
        dueDateLabel: String
    ): String {
        val cleanShop = shopName.ifBlank { "Smart Mobile Finance" }
        return "$cleanShop: Assalam-o-Alaikum $customerName, aapki baqi raqam ${InstallmentCalculator.formatPkr(remainingPkr)} hai (Due: $dueDateLabel). Baraye mehrbani qist waqt par jama karwayein."
    }

    fun sendDirectSimSms(
        context: Context,
        rawPhone: String,
        message: String
    ): Result<Unit> {
        val normalized = normalizePhoneForSms(rawPhone)
        if (normalized.length < 7) {
            return Result.failure(IllegalArgumentException("Enter a valid customer mobile number first."))
        }
        if (message.isBlank()) {
            return Result.failure(IllegalArgumentException("SMS message cannot be empty."))
        }
        if (!hasSendSmsPermission(context)) {
            return Result.failure(SecurityException("SMS permission is required to send via SIM."))
        }
        return try {
            @Suppress("DEPRECATION")
            val smsManager: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
                    ?: SmsManager.getDefault()
            } else {
                SmsManager.getDefault()
            }
            val parts = smsManager.divideMessage(message)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(normalized, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(normalized, null, message, null, null)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildWhatsAppFallbackIntent(rawPhone: String, message: String): Intent {
        val waDigits = normalizePhoneForWhatsApp(rawPhone)
        val encoded = runCatching { URLEncoder.encode(message, "UTF-8") }.getOrDefault(message)
        val url = if (waDigits.isNotBlank()) {
            "https://wa.me/$waDigits?text=$encoded"
        } else {
            "https://wa.me/?text=$encoded"
        }
        return Intent(Intent.ACTION_VIEW, Uri.parse(url))
    }

    fun buildSmsComposerIntent(rawPhone: String, message: String): Intent {
        val normalized = normalizePhoneForSms(rawPhone)
        return Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$normalized")).apply {
            putExtra("sms_body", message)
        }
    }
}
