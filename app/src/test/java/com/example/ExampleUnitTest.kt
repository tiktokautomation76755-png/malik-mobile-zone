package com.example

import com.example.data.model.CompatibilityTier
import com.example.data.model.CustomerRecord
import com.example.data.model.EnrollmentMethod
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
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
    fun `BusinessContactConfig preserves verified default owner and wallet info`() {
        val defaults = com.example.data.model.BusinessContactConfig()
        assertEquals("Shoaib Jameel", defaults.ownerName)
        assertEquals("03340727275", defaults.ownerPhone)
        assertEquals("Muhammad Jameel", defaults.jazzCashTitle)
        assertEquals("03017431791", defaults.jazzCashNumber)
        assertEquals("Shoaib Jameel", defaults.easyPaisaTitle)
        assertEquals("03157947021", defaults.easyPaisaNumber)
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
}
