package com.example

import com.example.data.model.AppReleaseInfo
import com.example.data.model.CompatibilityTier
import com.example.data.model.CustomerRecord
import com.example.data.model.EnrollmentMethod
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.model.PaymentReceiptSummary
import com.example.data.model.PaymentVerificationStatus
import com.example.data.remote.DcaExternalGateway
import com.example.data.remote.DcaRemoteResult
import com.example.dca.DeviceCompatibilityChecker
import com.example.dca.LocalPolicySnapshot
import com.example.dca.MasterPinCrypto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `calculatePlan computes financed principal, ceil monthly installment, and dates`() {
        val saleDate = 1_767_261_600_000L // Jan 1, 2026
        val plan = InstallmentCalculator.calculatePlan(
            totalPricePkr = 100_000L,
            downPaymentPkr = 30_000L,
            durationMonths = 7,
            dueDayOfMonth = 10,
            saleDateEpochMs = saleDate
        )
        assertEquals(100_000L, plan.totalPricePkr)
        assertEquals(30_000L, plan.downPaymentPkr)
        assertEquals(70_000L, plan.financedPrincipalPkr)
        assertEquals(10_000L, plan.monthlyInstallmentPkr)
        assertEquals(7L, plan.totalInstallments)
        assertTrue(plan.nextPaymentDateEpochMs > saleDate)
        assertTrue(plan.finalPaymentDateEpochMs > plan.nextPaymentDateEpochMs)
    }

    @Test
    fun `calculatePlan rounds odd remainder up cleanly and handles full down payment`() {
        val saleDate = 1_767_261_600_000L
        val oddPlan = InstallmentCalculator.calculatePlan(
            totalPricePkr = 50_000L,
            downPaymentPkr = 0L,
            durationMonths = 3,
            dueDayOfMonth = 5,
            saleDateEpochMs = saleDate
        )
        // 50,000 / 3 = 16,666.66 -> ceil = 16,667
        assertEquals(16_667L, oddPlan.monthlyInstallmentPkr)

        val paidInFull = InstallmentCalculator.calculatePlan(
            totalPricePkr = 45_000L,
            downPaymentPkr = 60_000L, // coerced to totalPricePkr
            durationMonths = 6,
            dueDayOfMonth = 5,
            saleDateEpochMs = saleDate
        )
        assertEquals(45_000L, paidInFull.downPaymentPkr)
        assertEquals(0L, paidInFull.financedPrincipalPkr)
        assertEquals(0L, paidInFull.monthlyInstallmentPkr)
    }

    @Test
    fun `computeOverdueStatus respects grace period, completion, and archive`() {
        val dueEpoch = 1_770_000_000_000L
        val dayMs = 24L * 60L * 60L * 1000L
        val baseCustomer = CustomerRecord(
            totalPricePkr = 100_000L,
            downPaymentPkr = 20_000L,
            remainingBalancePkr = 80_000L,
            monthlyInstallmentPkr = 10_000L,
            gracePeriodDays = 3L,
            nextPaymentDateEpochMs = dueEpoch
        )

        // Before due date
        val before = InstallmentCalculator.computeOverdueStatus(baseCustomer, dueEpoch - dayMs)
        assertEquals(FinancingStatus.ACTIVE, before.first)
        assertEquals(0L, before.second)
        assertFalse(before.third)

        // Within 3-day grace period
        val inGrace = InstallmentCalculator.computeOverdueStatus(baseCustomer, dueEpoch + 2 * dayMs)
        assertEquals(FinancingStatus.ACTIVE, inGrace.first)
        assertEquals(10_000L, inGrace.second)
        assertFalse(inGrace.third)

        // Past grace period
        val pastGrace = InstallmentCalculator.computeOverdueStatus(baseCustomer, dueEpoch + 4 * dayMs)
        assertEquals(FinancingStatus.OVERDUE, pastGrace.first)
        assertEquals(10_000L, pastGrace.second)
        assertTrue(pastGrace.third)

        // Completed customer
        val completed = InstallmentCalculator.computeOverdueStatus(
            baseCustomer.copy(remainingBalancePkr = 0L),
            dueEpoch + 10 * dayMs
        )
        assertEquals(FinancingStatus.COMPLETED, completed.first)
        assertEquals(0L, completed.second)

        // Archived customer
        val archived = InstallmentCalculator.computeOverdueStatus(
            baseCustomer.copy(archived = true),
            dueEpoch + 10 * dayMs
        )
        assertEquals(FinancingStatus.ARCHIVED, archived.first)
    }

    @Test
    fun `applyVerifiedPaymentMath and applyPaymentCorrectionMath maintain ledger invariants`() {
        val now = 1_770_000_000_000L
        val step1 = InstallmentCalculator.applyVerifiedPaymentMath(
            totalPricePkr = 100_000L,
            downPaymentPkr = 20_000L,
            currentTotalPaidPkr = 20_000L,
            currentRemainingBalancePkr = 80_000L,
            currentPaidInstallments = 0L,
            totalInstallments = 4L,
            dueDayOfMonth = 5L,
            currentNextPaymentDateEpochMs = now,
            paymentAmountPkr = 20_000L,
            nowEpochMs = now
        )
        assertEquals(40_000L, step1["totalPaidPkr"])
        assertEquals(60_000L, step1["remainingBalancePkr"])
        assertEquals(1L, step1["paidInstallments"])
        assertEquals(FinancingStatus.ACTIVE.name, step1["financingStatus"])

        // Correcting a VERIFIED payment from 20,000 -> 25,000 updates paid to 45,000, remaining 55,000, paidInstallments stays 1
        val correctedVerified = InstallmentCalculator.applyPaymentCorrectionMath(
            totalPricePkr = 100_000L,
            downPaymentPkr = 20_000L,
            currentTotalPaidPkr = 40_000L,
            currentPaidInstallments = 1L,
            totalInstallments = 4L,
            previousStatusRaw = PaymentVerificationStatus.VERIFIED.name,
            previousAmountPkr = 20_000L,
            correctedAmountPkr = 25_000L
        )
        assertEquals(45_000L, correctedVerified["totalPaidPkr"])
        assertEquals(55_000L, correctedVerified["remainingBalancePkr"])
        assertEquals(1L, correctedVerified["paidInstallments"])

        // Correcting a PENDING_VERIFICATION payment applies full corrected amount & increments paidInstallments once
        val correctedPending = InstallmentCalculator.applyPaymentCorrectionMath(
            totalPricePkr = 100_000L,
            downPaymentPkr = 20_000L,
            currentTotalPaidPkr = 40_000L,
            currentPaidInstallments = 1L,
            totalInstallments = 4L,
            previousStatusRaw = PaymentVerificationStatus.PENDING_VERIFICATION.name,
            previousAmountPkr = 10_000L,
            correctedAmountPkr = 60_000L
        )
        assertEquals(100_000L, correctedPending["totalPaidPkr"])
        assertEquals(0L, correctedPending["remainingBalancePkr"])
        assertEquals(2L, correctedPending["paidInstallments"])
        assertEquals(FinancingStatus.COMPLETED.name, correctedPending["financingStatus"])
    }

    @Test
    fun `IMEI format and GSMA Luhn checksum validation behave accurately`() {
        // 352073063322342 is a valid Luhn 15-digit IMEI (3+1+2+0+7+6+0+3+3+6+2+4+3+8+2 = 50 % 10 == 0)
        assertTrue(InstallmentCalculator.isValidImeiFormat("352073063322342"))
        assertTrue(InstallmentCalculator.isValidImeiLuhn("352073063322342"))

        // Bad check digit
        assertTrue(InstallmentCalculator.isValidImeiFormat("352073063322343"))
        assertFalse(InstallmentCalculator.isValidImeiLuhn("352073063322343"))

        // Short / non-numeric
        assertFalse(InstallmentCalculator.isValidImeiFormat("35207306332234"))
        assertFalse(InstallmentCalculator.isValidImeiFormat("35207306332234A"))
    }

    @Test
    fun `DeviceCompatibilityChecker classifies OEM tiers honestly`() {
        val samsung = DeviceCompatibilityChecker.evaluate("Samsung", "Galaxy A15", 14)
        assertEquals(CompatibilityTier.FULLY_SUPPORTED, samsung.tier)
        assertEquals(EnrollmentMethod.KNOX_GUARD, samsung.recommendedMethod)

        val pixel = DeviceCompatibilityChecker.evaluate("Google Pixel", "Pixel 8", 15)
        assertEquals(CompatibilityTier.FULLY_SUPPORTED, pixel.tier)
        assertEquals(EnrollmentMethod.ZERO_TOUCH, pixel.recommendedMethod)

        val infinix = DeviceCompatibilityChecker.evaluate("Infinix", "Hot 40", 13)
        assertEquals(CompatibilityTier.PARTIALLY_SUPPORTED, infinix.tier)
        assertEquals(EnrollmentMethod.ANDROID_ENTERPRISE_QR, infinix.recommendedMethod)

        val unlockedBootloader = DeviceCompatibilityChecker.evaluate("Samsung", "Galaxy S23", 14, hasGms = true, isBootloaderLocked = false)
        assertEquals(CompatibilityTier.NOT_SUPPORTED, unlockedBootloader.tier)
        assertEquals(EnrollmentMethod.UNSUPPORTED, unlockedBootloader.recommendedMethod)

        val legacyAndroid = DeviceCompatibilityChecker.evaluate("Xiaomi", "Redmi Note 4", 7)
        assertEquals(CompatibilityTier.NOT_SUPPORTED, legacyAndroid.tier)
    }

    @Test
    fun `DcaExternalGateway returns NotConfigured cleanly when placeholder credentials are active`() = runTest {
        val gateway = DcaExternalGateway()
        assertFalse(gateway.isConfigured(null))

        val lockRes = gateway.dispatchLock(
            overrideBaseUrl = null,
            imei1 = "352073063322343",
            request = com.example.data.remote.DcaCommandRequest("352073063322343", "SMF-2026-0001", "Overdue")
        )
        assertTrue(lockRes is DcaRemoteResult.NotConfigured)

        val enrollRes = gateway.dispatchEnroll(
            overrideBaseUrl = "https://sandbox.example.pk",
            request = com.example.data.remote.DcaEnrollRequest("352073063322343", null, "SER123", "SMF-2026-0001", "Samsung", "A15", "KNOX_GUARD")
        )
        // Even with base URL supplied, missing DCA_API_KEY in BuildConfig returns NotConfigured cleanly
        assertTrue(enrollRes is DcaRemoteResult.NotConfigured)
    }

    @Test
    fun `unarchiving customer derives COMPLETED, OVERDUE, or ACTIVE accurately without resetting paid accounts`() {
        val dueEpoch = 1_770_000_000_000L
        val dayMs = 24L * 60L * 60L * 1000L

        val completedArchived = CustomerRecord(
            totalPricePkr = 90_000L,
            remainingBalancePkr = 0L,
            archived = true,
            financingStatus = FinancingStatus.ARCHIVED.name
        )
        assertEquals(
            FinancingStatus.COMPLETED,
            InstallmentCalculator.computeOverdueStatus(completedArchived.copy(archived = false), dueEpoch).first
        )

        val overdueArchived = CustomerRecord(
            totalPricePkr = 90_000L,
            remainingBalancePkr = 30_000L,
            monthlyInstallmentPkr = 10_000L,
            gracePeriodDays = 2L,
            nextPaymentDateEpochMs = dueEpoch,
            archived = true,
            financingStatus = FinancingStatus.ARCHIVED.name
        )
        assertEquals(
            FinancingStatus.OVERDUE,
            InstallmentCalculator.computeOverdueStatus(overdueArchived.copy(archived = false), dueEpoch + 5 * dayMs).first
        )
    }

    @Test
    fun `recalculateAdjustedPlan clamps above paid installments, computes monthly ceil, and handles zero balance`() {
        val baseDue = 1_772_000_000_000L
        val adjusted = InstallmentCalculator.recalculateAdjustedPlan(
            remainingBalancePkr = 50_000L,
            paidInstallments = 2L,
            requestedTotalInstallments = 5L, // 3 remaining installments -> ceil(50,000 / 3) = 16,667
            overrideMonthlyInstallmentPkr = null,
            dueDayOfMonth = 15L,
            gracePeriodDays = 5L,
            baseNextDueDateEpochMs = baseDue
        )
        assertEquals(5L, adjusted.totalInstallments)
        assertEquals(16_667L, adjusted.monthlyInstallmentPkr)
        assertEquals(15L, adjusted.dueDayOfMonth)
        assertEquals(5L, adjusted.gracePeriodDays)
        assertTrue(adjusted.finalPaymentDateEpochMs > adjusted.nextPaymentDateEpochMs)

        // Clamps below paidInstallments (requesting 1 when 3 already paid -> clamps to 3)
        val clamped = InstallmentCalculator.recalculateAdjustedPlan(
            remainingBalancePkr = 20_000L,
            paidInstallments = 3L,
            requestedTotalInstallments = 1L,
            overrideMonthlyInstallmentPkr = 25_000L, // capped at remainingBalancePkr = 20,000
            dueDayOfMonth = 31L, // clamped to 28
            gracePeriodDays = 2L,
            baseNextDueDateEpochMs = baseDue
        )
        assertEquals(3L, clamped.totalInstallments)
        assertEquals(20_000L, clamped.monthlyInstallmentPkr)
        assertEquals(28L, clamped.dueDayOfMonth)

        // Zero remaining balance yields 0 monthly installment
        val zeroBal = InstallmentCalculator.recalculateAdjustedPlan(
            remainingBalancePkr = 0L,
            paidInstallments = 4L,
            requestedTotalInstallments = 4L,
            overrideMonthlyInstallmentPkr = 10_000L,
            dueDayOfMonth = 5L,
            gracePeriodDays = 3L,
            baseNextDueDateEpochMs = baseDue
        )
        assertEquals(0L, zeroBal.monthlyInstallmentPkr)
    }

    @Test
    fun `BusinessContactConfig initializes with neutral empty shop contact and wallet defaults`() {
        val defaults = com.example.data.model.BusinessContactConfig()
        assertEquals("", defaults.shopName)
        assertEquals("", defaults.ownerName)
        assertEquals("", defaults.ownerPhone)
        assertEquals("", defaults.jazzCashTitle)
        assertEquals("", defaults.jazzCashNumber)
        assertEquals("", defaults.easyPaisaTitle)
        assertEquals("", defaults.easyPaisaNumber)
        assertEquals("", defaults.bankName)
        assertEquals("", defaults.bankIban)
        assertFalse(defaults.biometricLockEnabled)
    }

    @Test
    fun `downward correction reopens remaining balance and full payoff clears overdueAmountPkr`() {
        val paidInFull = InstallmentCalculator.applyPaymentCorrectionMath(
            totalPricePkr = 100_000L,
            downPaymentPkr = 20_000L,
            currentTotalPaidPkr = 90_000L,
            currentPaidInstallments = 4L,
            totalInstallments = 4L,
            previousStatusRaw = PaymentVerificationStatus.VERIFIED.name,
            previousAmountPkr = 10_000L,
            correctedAmountPkr = 20_000L
        )
        assertEquals(0L, paidInFull["remainingBalancePkr"])
        assertEquals(0L, paidInFull["overdueAmountPkr"])
        assertEquals(FinancingStatus.COMPLETED.name, paidInFull["financingStatus"])

        val reopened = InstallmentCalculator.applyPaymentCorrectionMath(
            totalPricePkr = 100_000L,
            downPaymentPkr = 20_000L,
            currentTotalPaidPkr = 100_000L,
            currentPaidInstallments = 4L,
            totalInstallments = 4L,
            previousStatusRaw = PaymentVerificationStatus.VERIFIED.name,
            previousAmountPkr = 20_000L,
            correctedAmountPkr = 10_000L
        )
        assertEquals(90_000L, reopened["totalPaidPkr"])
        assertEquals(10_000L, reopened["remainingBalancePkr"])
        assertEquals(FinancingStatus.ACTIVE.name, reopened["financingStatus"])
    }

    @Test
    fun `MasterPinCrypto hashes with unique random salts and verifies accurately`() {
        val h1 = MasterPinCrypto.hashPin("7482")
        val h2 = MasterPinCrypto.hashPin("7482")
        assertTrue(h1.contains('$'))
        assertTrue(h1 != h2)
        assertTrue(MasterPinCrypto.verifyPin("7482", h1))
        assertTrue(MasterPinCrypto.verifyPin("7482", h2))
        assertFalse(MasterPinCrypto.verifyPin("0000", h1))
        assertFalse(MasterPinCrypto.verifyPin("", h1))
        assertFalse(MasterPinCrypto.verifyPin("7482", "invalid_hash"))
    }

    @Test
    fun `LocalPolicySnapshot enforces offline overdue lock and honors bypass and release`() {
        val dueEpoch = 1_770_000_000_000L
        val dayMs = 24L * 60L * 60L * 1000L

        val overdueOffline = LocalPolicySnapshot(
            customerId = "cust_1",
            remainingBalancePkr = 40_000L,
            monthlyInstallmentPkr = 10_000L,
            nextPaymentDateEpochMs = dueEpoch,
            gracePeriodDays = 3L,
            deviceLockStatus = com.example.data.model.DeviceLockStatus.UNLOCKED.name
        )
        assertFalse(overdueOffline.shouldEnforceLock(dueEpoch + 2 * dayMs))
        assertTrue(overdueOffline.shouldEnforceLock(dueEpoch + 4 * dayMs))

        val bypassed = overdueOffline.copy(adminBypassUntilEpochMs = dueEpoch + 6 * dayMs)
        assertFalse(bypassed.shouldEnforceLock(dueEpoch + 4 * dayMs))

        val released = overdueOffline.copy(
            deviceLockStatus = com.example.data.model.DeviceLockStatus.RELEASED.name,
            remainingBalancePkr = 0L
        )
        assertFalse(released.shouldEnforceLock(dueEpoch + 10 * dayMs))
    }

    @Test
    fun `formatDueCountdown formats due days, grace period, overdue days, and settled balance`() {
        val now = 1_770_000_000_000L
        val hourMs = 60L * 60L * 1000L
        val dayMs = 24L * hourMs

        assertEquals(
            "PAID IN FULL",
            com.example.ui.components.formatDueCountdown(now + dayMs, 3L, 0L, now)
        )
        assertEquals(
            "SCHEDULE PENDING",
            com.example.ui.components.formatDueCountdown(0L, 3L, 10_000L, now)
        )
        assertEquals(
            "DUE IN 5D 4H",
            com.example.ui.components.formatDueCountdown(now + 5 * dayMs + 4 * hourMs, 3L, 20_000L, now)
        )
        assertEquals(
            "GRACE 1D 12H LEFT",
            com.example.ui.components.formatDueCountdown(now - (dayMs + 12 * hourMs), 3L, 20_000L, now)
        )
        assertEquals(
            "OVERDUE 2D",
            com.example.ui.components.formatDueCountdown(now - 5 * dayMs, 3L, 20_000L, now)
        )
    }

    @Test
    fun `normalizePakistanWhatsAppNumber converts local 03XX and international formats cleanly`() {
        assertEquals("923001234567", com.example.ui.components.normalizePakistanWhatsAppNumber("0300-1234567"))
        assertEquals("923340727275", com.example.ui.components.normalizePakistanWhatsAppNumber("+92 334 0727275"))
        assertEquals("923157947021", com.example.ui.components.normalizePakistanWhatsAppNumber("3157947021"))
        assertEquals("923017431791", com.example.ui.components.normalizePakistanWhatsAppNumber("923017431791"))
    }

    @Test
    fun `normalizePakistanE164Phone, isValidPakistanMobile, and toLocal03Phone handle all formats accurately`() {
        assertEquals("+923001234567", InstallmentCalculator.normalizePakistanE164Phone("03001234567"))
        assertEquals("+923001234567", InstallmentCalculator.normalizePakistanE164Phone("+92 300 1234567"))
        assertEquals("+923001234567", InstallmentCalculator.normalizePakistanE164Phone("3001234567"))
        assertEquals("+923001234567", InstallmentCalculator.normalizePakistanE164Phone("00923001234567"))
        assertEquals("+923001234567", InstallmentCalculator.normalizePakistanE164Phone("9203001234567"))
        assertEquals("+923001234567", InstallmentCalculator.normalizePakistanE164Phone("009203001234567"))

        assertTrue(InstallmentCalculator.isValidPakistanMobile("03001234567"))
        assertTrue(InstallmentCalculator.isValidPakistanMobile("+923340727275"))
        assertFalse(InstallmentCalculator.isValidPakistanMobile("+92300123"))
        assertFalse(InstallmentCalculator.isValidPakistanMobile("02112345678"))

        assertEquals("03001234567", InstallmentCalculator.toLocal03Phone("+923001234567"))
    }

    @Test
    fun `LocalPolicySnapshot enforces isLocked boolean unless ownership is RELEASED`() {
        val now = 1_770_000_000_000L
        val lockedByBoolean = LocalPolicySnapshot(
            customerId = "cust_2",
            remainingBalancePkr = 25_000L,
            nextPaymentDateEpochMs = now + 5L * 24L * 60L * 60L * 1000L,
            deviceLockStatus = com.example.data.model.DeviceLockStatus.UNLOCKED.name,
            isLocked = true
        )
        assertTrue(lockedByBoolean.shouldEnforceLock(now))

        val releasedOverrides = lockedByBoolean.copy(
            deviceLockStatus = com.example.data.model.DeviceLockStatus.RELEASED.name
        )
        assertFalse(releasedOverrides.shouldEnforceLock(now))
    }

    @Test
    fun `AppReleaseInfo checks remote versionCode and valid URL before prompting OTA update`() {
        val validUpdate = AppReleaseInfo(
            versionCode = 3,
            versionName = "1.2.0",
            apkUrl = "https://github.com/example/releases/download/v1.2.0/app-release.apk",
            releaseNotes = "Bug fixes",
            forceUpdate = false
        )
        assertTrue(validUpdate.isUpdateAvailable(currentVersionCode = 2))
        assertFalse(validUpdate.isUpdateAvailable(currentVersionCode = 3))
        assertFalse(validUpdate.isUpdateAvailable(currentVersionCode = 4))

        val invalidUrl = validUpdate.copy(apkUrl = "ftp://invalid.example.com/app.apk")
        assertFalse(invalidUrl.isUpdateAvailable(currentVersionCode = 1))

        val blankUrl = validUpdate.copy(apkUrl = "   ")
        assertFalse(blankUrl.isUpdateAvailable(currentVersionCode = 1))
    }

    @Test
    fun `Guarantor formatGuarantorContact and parseGuarantorContact round-trip cleanly`() {
        val packed = InstallmentCalculator.formatGuarantorContact("Usman Malik", "0300-7654321")
        assertEquals("Usman Malik | 0300-7654321", packed)
        val (parsedName, parsedPhone) = InstallmentCalculator.parseGuarantorContact(packed)
        assertEquals("Usman Malik", parsedName)
        assertEquals("0300-7654321", parsedPhone)

        assertEquals(null, InstallmentCalculator.formatGuarantorContact("  ", ""))
        assertEquals("Ali Raza Test", InstallmentCalculator.formatGuarantorContact("Ali Raza | Test", ""))
    }

    @Test
    fun `isInstallmentDueToday matches same-day due timestamps and excludes completed or archived`() {
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 26, 14, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nowMs = cal.timeInMillis
        val dueTodayMorning = java.util.Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(java.util.Calendar.HOUR_OF_DAY, 10)
            set(java.util.Calendar.MINUTE, 0)
        }.timeInMillis

        val dueCustomer = CustomerRecord(
            remainingBalancePkr = 25_000L,
            nextPaymentDateEpochMs = dueTodayMorning,
            financingStatus = FinancingStatus.ACTIVE.name,
            archived = false
        )
        assertTrue(InstallmentCalculator.isInstallmentDueToday(dueCustomer, nowMs))
        assertFalse(InstallmentCalculator.isInstallmentDueToday(dueCustomer.copy(archived = true), nowMs))
        assertFalse(InstallmentCalculator.isInstallmentDueToday(dueCustomer.copy(remainingBalancePkr = 0L), nowMs))
        assertFalse(
            InstallmentCalculator.isInstallmentDueToday(
                dueCustomer.copy(nextPaymentDateEpochMs = dueTodayMorning + 2L * 24L * 60L * 60L * 1000L),
                nowMs
            )
        )
    }

    @Test
    fun `formatWhatsAppPaymentReceipt formats shop, customer, mobile, amounts, due date, and receipt ID`() {
        val dueDateCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 5, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val summary = PaymentReceiptSummary(
            shopName = "Malik Mobile Zone",
            customerName = "Bilal Ahmed",
            customerPhone = "+923001234567",
            mobileDevice = "Samsung Galaxy A55",
            paidAmountPkr = 12_500L,
            remainingBalancePkr = 37_500L,
            nextDueEpochMs = dueDateCal.timeInMillis,
            receiptNumber = "RCPT-998877"
        )
        val text = InstallmentCalculator.formatWhatsAppPaymentReceipt(summary)
        assertTrue(text.contains("Malik Mobile Zone"))
        assertTrue(text.contains("RCPT-998877"))
        assertTrue(text.contains("Bilal Ahmed"))
        assertTrue(text.contains("Samsung Galaxy A55"))
        assertTrue(text.contains("Rs. 12,500"))
        assertTrue(text.contains("Rs. 37,500"))
        assertTrue(text.contains("05 Dec 2026"))

        val settled = InstallmentCalculator.formatWhatsAppPaymentReceipt(
            summary.copy(remainingBalancePkr = 0L)
        )
        assertTrue(settled.contains("Paid in Full (Settled)"))
    }

    @Test
    fun `applyVerifiedPaymentMath with partial payment reduces balance without advancing installment count until settled`() {
        val now = 1_770_000_000_000L
        val partial = InstallmentCalculator.applyVerifiedPaymentMath(
            totalPricePkr = 100_000L,
            downPaymentPkr = 20_000L,
            currentTotalPaidPkr = 20_000L,
            currentRemainingBalancePkr = 80_000L,
            currentPaidInstallments = 0L,
            totalInstallments = 4L,
            dueDayOfMonth = 5L,
            currentNextPaymentDateEpochMs = now,
            paymentAmountPkr = 5_000L,
            nowEpochMs = now,
            isPartialPayment = true
        )
        assertEquals(25_000L, partial["totalPaidPkr"])
        assertEquals(75_000L, partial["remainingBalancePkr"])
        assertEquals(0L, partial["paidInstallments"])
        assertEquals(now, partial["nextPaymentDateEpochMs"])
        assertEquals(FinancingStatus.ACTIVE.name, partial["financingStatus"])
    }

    @Test
    fun `formatWhatsAppReminder formats UPCOMING_DUE, OVERDUE_WARNING, and LOCK_NOTICE accurately`() {
        val customer = CustomerRecord(
            customerCode = "SMF-2026-1010",
            fullName = "Zain Ali",
            mobileBrand = "Vivo",
            mobileModel = "V30",
            monthlyInstallmentPkr = 12_000L,
            remainingBalancePkr = 48_000L,
            nextPaymentDateEpochMs = 1_772_000_000_000L
        )
        val upcoming = InstallmentCalculator.formatWhatsAppReminder(
            com.example.data.model.WhatsAppReminderTemplate.UPCOMING_DUE,
            "Crescent Mobiles",
            customer
        )
        assertTrue(upcoming.contains("Crescent Mobiles"))
        assertTrue(upcoming.contains("Rs. 12,000"))

        val overdue = InstallmentCalculator.formatWhatsAppReminder(
            com.example.data.model.WhatsAppReminderTemplate.OVERDUE_WARNING,
            "Crescent Mobiles",
            customer
        )
        assertTrue(overdue.contains("OVERDUE REMINDER"))

        val lockNotice = InstallmentCalculator.formatWhatsAppReminder(
            com.example.data.model.WhatsAppReminderTemplate.LOCK_NOTICE,
            "Crescent Mobiles",
            customer
        )
        assertTrue(lockNotice.contains("FINAL LOCK NOTICE"))
        assertTrue(lockNotice.contains("Rs. 48,000"))
    }

    @Test
    fun `computeShopFinancialSummary accurately computes gross profit and net profit after expenses`() {
        val customers = listOf(
            CustomerRecord(totalPricePkr = 100_000L, purchaseCostPkr = 80_000L, totalPaidPkr = 60_000L, remainingBalancePkr = 40_000L),
            CustomerRecord(totalPricePkr = 50_000L, purchaseCostPkr = 35_000L, totalPaidPkr = 50_000L, remainingBalancePkr = 0L)
        )
        val expenses = listOf(
            com.example.data.model.ExpenseRecord(amountPkr = 10_000L),
            com.example.data.model.ExpenseRecord(amountPkr = 5_000L)
        )
        val summary = InstallmentCalculator.computeShopFinancialSummary(customers, expenses)
        assertEquals(150_000L, summary.grossSalesPkr)
        assertEquals(115_000L, summary.totalPurchaseCostPkr)
        assertEquals(15_000L, summary.totalExpensesPkr)
        assertEquals(35_000L, summary.grossProfitBeforeExpensesPkr)
        assertEquals(20_000L, summary.netProfitPkr)
        assertEquals(110_000L, summary.totalCollectedPkr)
        assertEquals(40_000L, summary.totalOutstandingPkr)
    }

    @Test
    fun `FirebaseInitializer fallback options match release package config`() {
        val config = FirebaseInitializer.fallbackConfig()
        assertEquals("1:828488113054:android:e27b478a28e28d58a8148f", config.applicationId)
        assertEquals("gen-lang-client-0570330442", config.projectId)
        assertEquals("gen-lang-client-0570330442.firebasestorage.app", config.storageBucket)
        assertEquals("828488113054", config.senderId)
        assertTrue(config.apiKey.startsWith("AIza"))
        assertEquals(
            "828488113054-atnoc34e1hjt9ds4nn8mgb2nvqjggu83.apps.googleusercontent.com",
            config.webClientId
        )
    }

    @Test
    fun `ImageCompressor stripDataUriPrefix handles Data-URIs and legacy raw Base64`() {
        val samplePayload = "SGVsbG8="
        assertEquals(
            samplePayload,
            com.example.util.ImageCompressor.stripDataUriPrefix("data:image/jpeg;base64,$samplePayload")
        )
        assertEquals(
            samplePayload,
            com.example.util.ImageCompressor.stripDataUriPrefix("data:image/png;base64,$samplePayload")
        )
        assertEquals(
            samplePayload,
            com.example.util.ImageCompressor.stripDataUriPrefix("  DATA:IMAGE/WEBP;BASE64, $samplePayload ")
        )
        assertEquals(
            samplePayload,
            com.example.util.ImageCompressor.stripDataUriPrefix("  $samplePayload  ")
        )
        assertEquals(1080, com.example.util.ImageCompressor.DEFAULT_MAX_LONGEST_EDGE_PX)
        assertEquals(50, com.example.util.ImageCompressor.DEFAULT_INITIAL_QUALITY)
    }

    @Test
    fun `ShopkeeperProfile billingMode tokens monthly expiry blocked status and +92 phone display behave accurately`() {
        val nowMs = 1_780_000_000_000L
        val tokenActive = com.example.data.model.ShopkeeperProfile(
            uid = "sk_1",
            billingMode = com.example.data.model.ShopkeeperProfile.BILLING_MODE_TOKENS,
            tokens = 5L,
            status = com.example.data.model.ShopkeeperProfile.STATUS_ACTIVE,
            phone = "03001234567"
        )
        assertFalse(tokenActive.isBlocked)
        assertTrue(tokenActive.canLockNewDevice(nowMs))
        assertEquals("5 Token(s) Remaining", tokenActive.billingSummaryText(nowMs))
        assertEquals("+923001234567", InstallmentCalculator.formatPakistanPhoneDisplay("03001234567"))

        val zeroTokens = tokenActive.copy(tokens = 0L)
        assertFalse(zeroTokens.canLockNewDevice(nowMs))

        val monthlyActive = tokenActive.copy(
            billingMode = com.example.data.model.ShopkeeperProfile.BILLING_MODE_MONTHLY,
            monthlyExpiryEpochMs = nowMs + 86_400_000L
        )
        assertTrue(monthlyActive.isMonthlyMode)
        assertFalse(monthlyActive.isMonthlyExpired(nowMs))
        assertTrue(monthlyActive.canLockNewDevice(nowMs))

        val monthlyExpired = monthlyActive.copy(monthlyExpiryEpochMs = nowMs - 86_400_000L)
        assertTrue(monthlyExpired.isMonthlyExpired(nowMs))
        assertFalse(monthlyExpired.canLockNewDevice(nowMs))

        val blockedProfile = monthlyActive.copy(status = com.example.data.model.ShopkeeperProfile.STATUS_BLOCKED)
        assertTrue(blockedProfile.isBlocked)
        assertFalse(blockedProfile.canLockNewDevice(nowMs))
    }

    @Test
    fun `AppReleaseInfo supports playStoreUrl fallback and preserves apkChecksum`() {
        val playOnlyRelease = AppReleaseInfo(
            versionCode = 5,
            versionName = "1.3.0",
            apkUrl = "",
            playStoreUrl = "https://play.google.com/store/apps/details?id=com.aistudio.smartmobilefinance.pkzmxq",
            apkChecksum = "SHA256_URLSAFE_CHECKSUM_SAMPLE",
            releaseNotes = "Play Store rollout",
            forceUpdate = true
        )
        assertFalse(playOnlyRelease.hasValidApkUrl())
        assertTrue(playOnlyRelease.hasValidPlayStoreUrl())
        assertTrue(playOnlyRelease.isUpdateAvailable(currentVersionCode = 2))
        assertFalse(playOnlyRelease.isUpdateAvailable(currentVersionCode = 5))
        assertEquals("SHA256_URLSAFE_CHECKSUM_SAMPLE", playOnlyRelease.apkChecksum)
    }
}
