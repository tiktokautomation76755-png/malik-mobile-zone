package com.example

import android.Manifest
import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AdminUser
import com.example.data.model.AppNotification
import com.example.data.model.BusinessContactConfig
import com.example.data.model.CustomerRecord
import com.example.data.model.DeviceConditionType
import com.example.data.model.InstallmentCalculator
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentRecord
import com.example.data.model.ShopReminderSettings
import com.example.data.model.ShopkeeperProfile
import com.example.data.repository.FinanceRepository
import com.example.dca.DeviceControlManager
import com.example.dca.DpcActionResult
import com.example.dca.DpcLocalPolicyStore
import com.example.dca.QrProvisioningGenerator
import com.example.export.ReportExporter
import com.example.location.LocationTrackingManager
import androidx.compose.runtime.mutableStateOf
import com.example.ui.admin.AdminDashboardMetrics
import com.example.ui.admin.AdminDashboardScreen
import com.example.ui.admin.AdminSettingsScreen
import com.example.ui.admin.CustomerDetailScreen
import com.example.ui.admin.CustomerRegistrationScreen
import com.example.ui.admin.DeviceEnrollmentCenterScreen
import com.example.ui.admin.NotificationsScreen
import com.example.ui.admin.PaymentsScreen
import com.example.ui.admin.ShopkeeperSuspendedScreen
import com.example.ui.admin.ShopkeeperTopUpDialog
import com.example.ui.admin.ShopkeeperTopUpPrompt
import com.example.ui.admin.UiState
import com.example.ui.auth.AuthScreen
import com.example.ui.components.BusinessContactInfo
import com.example.ui.components.ContactAndPaymentScreen
import com.example.ui.components.SignaturePadCard
import com.example.ui.components.generateStampedThumbprintBitmap
import com.example.ui.components.launchActivitySafely
import com.example.ui.customer.CustomerPortalContent
import com.example.ui.theme.SmartMobileFinanceTheme
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun clearFileProviderStaticCacheForRobolectricIsolation() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    @Test
    fun `app resources and Firebase applet configuration are present and non-empty`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Smart Mobile Finance", context.getString(R.string.app_name))
        val dbId = context.getString(R.string.firestore_database_id)
        assertTrue(dbId.startsWith("ai-studio-android-malikmob-"))
        val webClientId = context.getString(R.string.default_web_client_id)
        assertTrue(webClientId.endsWith(".apps.googleusercontent.com"))
    }

    @Test
    fun `QrProvisioningGenerator produces valid Android Enterprise JSON, URL-safe checksums, package checksum mode, and ZXing QR bitmap`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val payloadJson = QrProvisioningGenerator.buildAndroidEnterpriseProvisioningJson(
            context = context,
            customerId = "cust_101",
            customerCode = "SMF-2026-1001",
            imei1 = "352073063322343",
            apkDownloadUrl = "",
            wifiSsid = "ShopWiFi",
            wifiPassword = "secret123"
        )
        val parsed = JSONObject(payloadJson)
        assertTrue(parsed.getString("android.app.extra.PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME").contains("SmartFinanceDeviceAdminReceiver"))
        assertEquals(
            "https://github.com/tiktokautomation76755-png/malik-mobile-zone/releases/download/v1.0.0/app-release.apk",
            parsed.getString("android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_DOWNLOAD_LOCATION")
        )
        assertTrue(parsed.getBoolean("android.app.extra.PROVISIONING_SKIP_ENCRYPTION"))
        assertTrue(parsed.getBoolean("android.app.extra.PROVISIONING_LEAVE_ALL_SYSTEM_APPS_ENABLED"))
        assertEquals("Asia/Karachi", parsed.getString("android.app.extra.PROVISIONING_TIME_ZONE"))
        assertEquals("ShopWiFi", parsed.getString("android.app.extra.PROVISIONING_WIFI_SSID"))
        val extras = parsed.getJSONObject("android.app.extra.PROVISIONING_ADMIN_EXTRAS_BUNDLE")
        assertEquals("SMF-2026-1001", extras.getString("customerCode"))
        assertEquals("352073063322343", extras.getString("imei1"))

        // Verify colon-separated hex SHA-256 normalizes into URL-safe Base64 without padding and package checksum omits conflicting signature checksum
        val sampleHex = "SHA256:00:01:02:03:04:05:06:07:08:09:0a:0b:0c:0d:0e:0f:10:11:12:13:14:15:16:17:18:19:1a:1b:1c:1d:1e:1f"
        val expectedUrlSafe = QrProvisioningGenerator.normalizeChecksumToUrlSafeBase64(sampleHex)
        assertFalse(expectedUrlSafe.contains("="))
        assertFalse(expectedUrlSafe.contains("+"))
        assertFalse(expectedUrlSafe.contains("/"))

        val packageModeJson = QrProvisioningGenerator.buildAndroidEnterpriseProvisioningJson(
            context = context,
            customerId = "cust_102",
            customerCode = "SMF-2026-1002",
            imei1 = "352073063322342",
            apkDownloadUrl = "https://github.com/tiktokautomation76755-png/malik-mobile-zone/releases/download/v1.0.0/app-release.apk",
            overridePackageChecksum = sampleHex,
            usePackageChecksum = true
        )
        val parsedPkg = JSONObject(packageModeJson)
        assertEquals(expectedUrlSafe, parsedPkg.getString("android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_CHECKSUM"))
        assertFalse(parsedPkg.has("android.app.extra.PROVISIONING_DEVICE_ADMIN_SIGNATURE_CHECKSUM"))
        assertTrue(parsedPkg.getBoolean("android.app.extra.PROVISIONING_SKIP_ENCRYPTION"))

        val qrBitmap = QrProvisioningGenerator.generateQrBitmap(payloadJson, 320)
        assertNotNull(qrBitmap)
        assertEquals(320, qrBitmap!!.width)
        assertEquals(320, qrBitmap.height)
    }

    @Test
    fun `DeviceControlManager inspects status, builds Device Admin intent, and enforces RequiresProvisioning safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dcm = DeviceControlManager(context)
        val status = dcm.inspectLocalDpcStatus()

        assertEquals(context.packageName, status.packageName)
        assertFalse(status.isDeviceOwner)
        assertFalse(status.isDeviceAdminActive)

        val adminIntent = dcm.buildActivateDeviceAdminIntent()
        assertEquals("android.app.action.ADD_DEVICE_ADMIN", adminIntent.action)
        assertNotNull(adminIntent.getParcelableExtra("android.app.extra.DEVICE_ADMIN", android.content.ComponentName::class.java))

        val lockRes = dcm.applyLockNow("Overdue test")
        assertTrue(lockRes is DpcActionResult.RequiresProvisioning)

        val uninstallRes = dcm.setUninstallProtection(true)
        assertTrue(uninstallRes is DpcActionResult.RequiresProvisioning)
    }

    @Test
    fun `LocationTrackingManager enforces permissions and constructs valid geo Maps intent`() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val manager = LocationTrackingManager(app)

        assertFalse(manager.hasForegroundLocationPermission())
        val deniedResult = manager.fetchCurrentLocation()
        assertTrue(deniedResult.isFailure)
        assertTrue(deniedResult.exceptionOrNull() is SecurityException)

        Shadows.shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        assertTrue(manager.hasForegroundLocationPermission())

        val mapsIntent = manager.buildOpenInMapsIntent(31.5204, 74.3587, "Ali Raza")
        assertEquals(Intent.ACTION_VIEW, mapsIntent.action)
        val uriString = mapsIntent.data.toString()
        assertTrue(uriString.startsWith("geo:31.5204,74.3587"))
    }

    @Test
    fun `ReportExporter generates Excel XML, FileProvider share URI, cleans temp cache, and wraps native PdfDocument errors safely on JVM`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val customer = CustomerRecord(
            id = "cust_1",
            customerCode = "SMF-2026-0001",
            fullName = "Ali Raza",
            cnicNumber = "35202-1234567-1",
            mobileBrand = "Samsung",
            mobileModel = "Galaxy A35",
            imei1 = "352073063322342",
            totalPricePkr = 115_000L,
            downPaymentPkr = 35_000L,
            totalPaidPkr = 45_000L,
            remainingBalancePkr = 70_000L,
            monthlyInstallmentPkr = 10_000L,
            totalInstallments = 8L,
            paidInstallments = 1L,
            financingStatus = "ACTIVE",
            deviceLockStatus = "UNLOCKED"
        )
        val payment = PaymentRecord(
            id = "pay_1",
            customerId = "cust_1",
            customerCode = "SMF-2026-0001",
            customerName = "Ali Raza",
            amountPkr = 10_000L,
            paymentMethod = PaymentMethod.BANK_TRANSFER.name,
            referenceNumber = "IBFT-1234",
            receiptNumber = "RCPT-2026-001",
            installmentNumber = 1L,
            verificationStatus = "VERIFIED",
            paidAtEpochMs = System.currentTimeMillis()
        )

        // Android's PdfDocument relies on native Skia libandroid_runtime unavailable in Robolectric JVM; verify Result catches safely.
        val reportPdfResult = ReportExporter.exportBusinessReportPdf(context, listOf(customer), listOf(payment))
        assertTrue(reportPdfResult.isSuccess || reportPdfResult.exceptionOrNull() is IllegalStateException)

        val receiptPdfResult = ReportExporter.exportPaymentReceiptPdf(context, customer, payment)
        assertTrue(receiptPdfResult.isSuccess || receiptPdfResult.exceptionOrNull() is IllegalStateException)

        val excelFile = ReportExporter.exportBusinessReportExcelXml(context, listOf(customer), listOf(payment)).getOrThrow()
        assertTrue(excelFile.exists() && excelFile.length() > 100L)
        val xmlContent = excelFile.readText()
        assertTrue(xmlContent.contains("<Workbook"))
        assertTrue(xmlContent.contains("SMF-2026-0001"))
        assertTrue(xmlContent.contains("RCPT-2026-001"))

        val shareIntent = ReportExporter.buildShareFileIntent(context, excelFile, "application/vnd.ms-excel")
        assertEquals(Intent.ACTION_SEND, shareIntent.action)
        val streamUri = shareIntent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        assertNotNull(streamUri)
        assertTrue(streamUri.toString().contains("${context.packageName}.fileprovider"))

        val cacheBefore = ReportExporter.calculateTempCacheBytes(context)
        assertTrue(cacheBefore > 0L)
        val freed = ReportExporter.clearTemporaryCache(context)
        assertTrue(freed > 0L)
        assertEquals(0L, ReportExporter.calculateTempCacheBytes(context))
    }

    @Test
    fun `compressUriToBase64 scales down large KYC images cleanly as Data-URI under 450KB Firestore limit`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempImg = File(context.cacheDir, "sample_cnic.png")
        val bmp = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
        ByteArrayOutputStream().use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            tempImg.writeBytes(it.toByteArray())
        }
        val base64 = FinanceRepository.compressUriToBase64(context, Uri.fromFile(tempImg))
        assertNotNull(base64)
        assertTrue(base64!!.startsWith(com.example.util.ImageCompressor.JPEG_DATA_URI_PREFIX))
        assertTrue(base64.length in 10..450_000)

        val decodedBytes = Base64.decode(com.example.util.ImageCompressor.stripDataUriPrefix(base64), Base64.NO_WRAP)
        val decodedBmp = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
        assertNotNull(decodedBmp)
        assertTrue(decodedBmp.width <= 800 && decodedBmp.height <= 800)
        tempImg.delete()
    }

    @Test
    fun `CustomerRegistrationScreen enforces required KYC and 15-digit IMEI validation before submit`() {
        var submitted = false
        composeRule.setContent {
            SmartMobileFinanceTheme {
                CustomerRegistrationScreen(
                    isBusy = false,
                    onBack = {},
                    onSubmit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ ->
                        submitted = true
                    }
                )
            }
        }

        composeRule.onAllNodesWithText("Due Day (1-28)").assertCountEquals(0)
        composeRule.onNodeWithTag("reg_full_name").performScrollTo().performTextInput("Ali Raza")
        composeRule.onNodeWithTag("reg_father_name").performScrollTo().performTextInput("Muhammad Ashraf")
        composeRule.onNodeWithTag("reg_primary_phone").performScrollTo().performTextInput("03001234567")
        composeRule.onNodeWithTag("reg_cnic").performScrollTo().performTextInput("35202-1234567-1")
        composeRule.onNodeWithTag("reg_email").performScrollTo().performTextInput("ali.raza@gmail.com")
        composeRule.onNodeWithTag("reg_address").performScrollTo().performTextInput("Gulberg III Lahore")
        composeRule.onNodeWithTag("reg_step_next_1").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reg_brand").performScrollTo().performTextInput("Samsung")
        composeRule.onNodeWithTag("reg_model").performScrollTo().performTextInput("Galaxy A35")
        composeRule.onNodeWithTag("reg_imei1").performScrollTo().performTextInput("12345") // Too short
        composeRule.onNodeWithTag("reg_serial").performScrollTo().performTextInput("SER9988")
        composeRule.onNodeWithTag("reg_total_price").performScrollTo().performTextInput("85000")
        composeRule.onNodeWithTag("reg_down_payment").performScrollTo().performTextInput("25000")
        composeRule.onNodeWithTag("reg_duration_months").performScrollTo().performTextInput("6")

        composeRule.onNodeWithTag("reg_step_next_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(submitted)
        composeRule.onNodeWithText("Enter a valid 15-digit numeric IMEI 1.").assertIsDisplayed()

        // Complete valid 15-digit GSMA Luhn IMEI, advance to Step 3, and submit
        composeRule.onNodeWithTag("reg_imei1").performScrollTo().performTextInput("6789012343")
        composeRule.onNodeWithTag("reg_step_next_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("submit_customer_registration").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(submitted)
    }

    @Test
    fun `ContactAndPaymentScreen displays configured owner, wallet, and bank details, launches dialer intent, and copies account numbers with confirmation`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val confirmations = mutableListOf<String>()
        val cfg = BusinessContactConfig(
            shopName = "Crescent Mobile Store",
            ownerName = "Tariq Mahmood",
            ownerPhone = "03001234567",
            jazzCashTitle = "Crescent Store",
            jazzCashNumber = "03017778899",
            easyPaisaTitle = "Tariq Mahmood",
            easyPaisaNumber = "03457778899",
            bankName = "Meezan Bank",
            bankAccountTitle = "Crescent Mobiles",
            bankIban = "PK36MEZN0002110101234567"
        )

        composeRule.setContent {
            SmartMobileFinanceTheme {
                ContactAndPaymentScreen(
                    onBack = {},
                    onShowConfirmation = { confirmations += it },
                    contactConfig = cfg
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("contact_us_screen").performScrollToNode(hasTestTag("contact_owner_call_btn"))
        composeRule.onNodeWithText("Tariq Mahmood").assertIsDisplayed()
        composeRule.onNodeWithText("+923001234567").assertIsDisplayed()

        composeRule.onNodeWithTag("contact_owner_call_btn").performClick()
        composeRule.waitForIdle()
        val dialIntent = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull(dialIntent)
        assertEquals(Intent.ACTION_DIAL, dialIntent.action)
        assertEquals("tel:+923001234567", dialIntent.dataString)

        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        composeRule.onNodeWithTag("contact_us_screen").performScrollToNode(hasTestTag("copy_jazzcash_btn"))
        composeRule.onNodeWithText("Crescent Store").assertIsDisplayed()
        composeRule.onNodeWithText("+923017778899").assertIsDisplayed()
        composeRule.onNodeWithTag("copy_jazzcash_btn").performClick()
        composeRule.waitForIdle()

        assertEquals(
            "+923017778899",
            clipboard.primaryClip?.getItemAt(0)?.text?.toString()
        )
        assertTrue(confirmations.last().contains("+923017778899"))
        composeRule.onNodeWithTag("copy_confirmation_banner").assertIsDisplayed()

        composeRule.onNodeWithTag("contact_us_screen").performScrollToNode(hasTestTag("copy_easypaisa_btn"))
        composeRule.onNodeWithText("+923457778899").assertIsDisplayed()
        composeRule.onNodeWithTag("copy_easypaisa_btn").performClick()
        composeRule.waitForIdle()

        assertEquals(
            "+923457778899",
            clipboard.primaryClip?.getItemAt(0)?.text?.toString()
        )
        assertTrue(confirmations.last().contains("+923457778899"))
        composeRule.onNodeWithTag("copy_confirmation_banner").assertIsDisplayed()
    }

    @Test
    fun `CustomerPortalContent maintains navigation backstack, reaches Contact Us from dashboard and top menu, and shows exit dialog on Home`() {
        val sampleCustomer = CustomerRecord(
            id = "cust_nav_1",
            customerCode = "SMF-2026-2026",
            fullName = "Bilal Ahmed",
            mobileBrand = "Samsung",
            mobileModel = "Galaxy A55",
            imei1 = "352073063322342",
            totalPricePkr = 120_000L,
            downPaymentPkr = 20_000L,
            totalPaidPkr = 40_000L,
            remainingBalancePkr = 80_000L,
            monthlyInstallmentPkr = 10_000L,
            totalInstallments = 10L,
            paidInstallments = 2L,
            financingStatus = "ACTIVE",
            deviceLockStatus = "UNLOCKED",
            agreementSigned = true
        )

        var exitConfirmed = false
        lateinit var backDispatcher: OnBackPressedDispatcher

        composeRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            SmartMobileFinanceTheme {
                CustomerPortalContent(
                    customerState = UiState.Success(sampleCustomer),
                    paymentsState = UiState.Success(emptyList()),
                    notificationsState = UiState.Success(emptyList()),
                    customerDocs = emptyList(),
                    localDpcStatus = null,
                    statusBanner = null,
                    onClearBanner = {},
                    onAcceptAgreement = {},
                    onRefreshDpc = {},
                    onToggleConsent = { _, _ -> },
                    onSyncGps = {},
                    onMarkAlertRead = {},
                    onSignOut = {},
                    onExitApp = { exitConfirmed = true }
                )
            }
        }

        // Start on Home dashboard
        composeRule.onNodeWithText("Bilal Ahmed").assertIsDisplayed()

        // Access Contact Us from Dashboard card, then press Back to return to Home
        composeRule.onNodeWithTag("customer_overview_list")
            .performScrollToNode(hasTestTag("customer_dashboard_contact_btn"))
        composeRule.onNodeWithTag("customer_dashboard_contact_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("contact_us_screen").assertIsDisplayed()

        composeRule.runOnUiThread { backDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("contact_us_screen").assertDoesNotExist()
        composeRule.onNodeWithTag("customer_overview_list").assertIsDisplayed().performScrollToIndex(0)
        composeRule.onNodeWithText("Bilal Ahmed").assertIsDisplayed()

        // Navigate Home -> Payments -> Topbar Contact Us -> Back -> Payments -> Back -> Home
        composeRule.onNodeWithTag("customer_tab_payments").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("My Payment History (0)").assertIsDisplayed()

        composeRule.onNodeWithTag("customer_topbar_contact_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("contact_us_screen").assertIsDisplayed()

        composeRule.runOnUiThread { backDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("My Payment History (0)").assertIsDisplayed()

        composeRule.runOnUiThread { backDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_overview_list").assertIsDisplayed().performScrollToIndex(0)
        composeRule.onNodeWithText("Bilal Ahmed").assertIsDisplayed()
        composeRule.onAllNodesWithTag("exit_confirmation_dialog").assertCountEquals(0)

        // Pressing Back on main Home dashboard triggers Exit Confirmation Dialog
        composeRule.runOnUiThread { backDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("exit_confirmation_dialog").assertIsDisplayed()
        assertFalse(exitConfirmed)

        // Dismiss keeps user in the app
        composeRule.onNodeWithTag("cancel_exit_button").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("exit_confirmation_dialog").assertCountEquals(0)
        composeRule.onNodeWithTag("customer_overview_list").assertIsDisplayed()

        // Confirm exits cleanly
        composeRule.runOnUiThread { backDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_exit_button").performClick()
        composeRule.waitForIdle()
        assertTrue(exitConfirmed)
    }

    @Test
    fun `AdminDashboardScreen displays Contact Us card and triggers navigation callback`() {
        var contactClicked = false
        composeRule.setContent {
            SmartMobileFinanceTheme {
                AdminDashboardScreen(
                    customersState = UiState.Success(emptyList()),
                    paymentsState = UiState.Success(emptyList()),
                    unreadNotificationsCount = 0,
                    storageStats = null,
                    metricsCalculator = { _, _ -> AdminDashboardMetrics() },
                    onOpenRegisterCustomer = {},
                    onOpenEnrollmentCenter = {},
                    onOpenReports = {},
                    onOpenNotifications = {},
                    onOpenContactUs = { contactClicked = true },
                    onSelectCustomer = {},
                    onSendReminder = {}
                )
            }
        }

        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("dashboard_contact_us_btn"))
        composeRule.onNodeWithTag("dashboard_contact_us_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(contactClicked)
    }

    @Test
    fun `CustomerPortalContent allows submitting payment or account dispute for manual review`() {
        val sampleCustomer = CustomerRecord(
            id = "cust_disp_1",
            customerCode = "SMF-2026-3030",
            fullName = "Hamza Tariq",
            mobileBrand = "Xiaomi",
            mobileModel = "Redmi Note 13",
            imei1 = "352073063322342",
            totalPricePkr = 80_000L,
            downPaymentPkr = 20_000L,
            totalPaidPkr = 20_000L,
            remainingBalancePkr = 60_000L,
            monthlyInstallmentPkr = 10_000L,
            totalInstallments = 6L,
            paidInstallments = 0L,
            financingStatus = "ACTIVE",
            deviceLockStatus = "UNLOCKED",
            agreementSigned = true
        )

        var submittedSubject = ""
        var submittedReason = ""

        composeRule.setContent {
            SmartMobileFinanceTheme {
                CustomerPortalContent(
                    customerState = UiState.Success(sampleCustomer),
                    paymentsState = UiState.Success(emptyList()),
                    notificationsState = UiState.Success(emptyList()),
                    customerDocs = emptyList(),
                    localDpcStatus = null,
                    statusBanner = null,
                    onClearBanner = {},
                    onAcceptAgreement = {},
                    onRefreshDpc = {},
                    onToggleConsent = { _, _ -> },
                    onSyncGps = {},
                    onMarkAlertRead = {},
                    onSubmitDispute = { _, _, subject, reason ->
                        submittedSubject = subject
                        submittedReason = reason
                    },
                    onSignOut = {}
                )
            }
        }

        composeRule.onNodeWithTag("customer_tab_payments").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("customer_dispute_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_dispute_dialog").assertIsDisplayed()

        composeRule.onNodeWithTag("dispute_reason_input").performTextInput("Paid PKR 10,000 via Easypaisa TID 9918273")
        composeRule.onNodeWithTag("submit_dispute_btn").performClick()
        composeRule.waitForIdle()

        assertEquals("Balance / Account Review", submittedSubject)
        assertTrue(submittedReason.contains("9918273"))
    }

    @Test
    fun `Admin NotificationsScreen supports manual dispute review and customer resolution`() {
        val dispute = AppNotification(
            id = "notif_disp_1",
            recipientRole = "ADMIN",
            customerId = "cust_1",
            customerUid = "uid_1",
            customerEmail = "hamza@example.pk",
            category = "DISPUTE_REVIEW",
            title = "SMF-2026-3030: Receipt Dispute",
            message = "Easypaisa transfer sent today.",
            readStatus = false
        )

        var resolvedDecision = ""
        var resolvedNote = ""

        composeRule.setContent {
            SmartMobileFinanceTheme {
                NotificationsScreen(
                    notificationsState = UiState.Success(listOf(dispute)),
                    onMarkRead = {},
                    isBusy = false,
                    onResolveDispute = { _, decision, note ->
                        resolvedDecision = decision
                        resolvedNote = note
                    }
                )
            }
        }

        composeRule.onNodeWithTag("admin_review_dispute_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_dispute_review_dialog").assertIsDisplayed()

        composeRule.onNodeWithTag("admin_review_note_input").performTextInput("Verified bank SMS and updated installment balance.")
        composeRule.onNodeWithTag("admin_submit_review_btn").performClick()
        composeRule.waitForIdle()

        assertEquals("Adjustment Applied", resolvedDecision)
        assertTrue(resolvedNote.contains("Verified bank SMS"))
    }

    @Test
    fun `AdminSettingsScreen edits shopkeeper profile, Contact Us settings, and displays Shopkeeper Plan and Billing card`() {
        var savedProfileName = ""
        var savedContact: BusinessContactConfig? = null

        val shopkeeper = AdminUser(
            id = "shop_1",
            uid = "shop_1",
            email = "shopkeeper@malikmobile.pk",
            displayName = "Shoaib Shopkeeper",
            role = "OWNER"
        )
        val shopkeeperProfile = ShopkeeperProfile(
            id = "shop_1",
            uid = "shop_1",
            email = "shopkeeper@malikmobile.pk",
            phone = "03001234567",
            shopName = "Malik Mobile Zone",
            displayName = "Shoaib Shopkeeper",
            billingMode = ShopkeeperProfile.BILLING_MODE_TOKENS,
            tokens = 12L,
            status = ShopkeeperProfile.STATUS_ACTIVE
        )

        composeRule.setContent {
            SmartMobileFinanceTheme {
                AdminSettingsScreen(
                    currentAdminUid = "shop_1",
                    currentAdminEmail = "shopkeeper@malikmobile.pk",
                    adminsState = UiState.Success(listOf(shopkeeper)),
                    businessContact = BusinessContactConfig(),
                    isBusy = false,
                    onBack = {},
                    onSaveOwnProfile = { _, name, _ -> savedProfileName = name },
                    onSaveBusinessContact = { savedContact = it },
                    onOpenContactPreview = {},
                    onOpenReports = {},
                    onOpenAuditLogs = {},
                    onOpenDcaConfig = {},
                    shopkeeperProfile = shopkeeperProfile,
                    supportPhone = "03007654321"
                )
            }
        }

        // Shopkeeper Plan & Billing card is shown with tokens and zero Super Admin staff controls
        composeRule.onNodeWithTag("shopkeeper_billing_card").assertIsDisplayed()
        composeRule.onNodeWithText("Shopkeeper Plan & Billing").assertIsDisplayed()
        composeRule.onNodeWithText("Tokens Plan").assertIsDisplayed()
        composeRule.onNodeWithText("12 Tokens").assertIsDisplayed()
        composeRule.onNodeWithText("+923007654321", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithTag("add_staff_admin_btn").assertCountEquals(0)
        composeRule.onAllNodesWithTag("master_sms_gateway_switch").assertCountEquals(0)

        // Update Shopkeeper Profile Name
        composeRule.onNodeWithTag("admin_settings_screen").performScrollToNode(hasTestTag("admin_profile_name_input"))
        composeRule.onNodeWithTag("admin_profile_name_input").performScrollTo().performTextReplacement("Malik Shaheen")
        composeRule.onNodeWithTag("save_admin_profile_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("Malik Shaheen", savedProfileName)

        // Update Contact Us Owner Phone & JazzCash Number
        composeRule.onNodeWithTag("admin_settings_screen").performScrollToNode(hasTestTag("settings_owner_phone_input"))
        composeRule.onNodeWithTag("settings_owner_phone_input").performScrollTo().performTextReplacement("03009998887")
        composeRule.onNodeWithTag("admin_settings_screen").performScrollToNode(hasTestTag("save_contact_settings_btn"))
        composeRule.onNodeWithTag("save_contact_settings_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("03009998887", savedContact?.ownerPhone)
    }

    @Test
    fun `CustomerDetailScreen supports editing Device & IMEI, Rescheduling Plan, Managing Login, and Deactivating`() {
        val sampleCustomer = CustomerRecord(
            id = "cust_detail_1",
            customerCode = "SMF-2026-8888",
            fullName = "Usman Tariq",
            primaryPhone = "03005556667",
            cnicNumber = "35202-7654321-1",
            address = "Model Town Lahore",
            customerEmail = "usman@example.pk",
            customerUid = "uid_usman_123456",
            mobileBrand = "Samsung",
            mobileModel = "Galaxy A35",
            imei1 = "352073063322342",
            serialNumber = "SER-001",
            deviceConditionType = DeviceConditionType.NEW.name,
            totalPricePkr = 120_000L,
            downPaymentPkr = 20_000L,
            totalPaidPkr = 40_000L,
            remainingBalancePkr = 80_000L,
            monthlyInstallmentPkr = 10_000L,
            totalInstallments = 10L,
            paidInstallments = 2L,
            dueDayOfMonth = 5L,
            gracePeriodDays = 3L,
            portalAccessEnabled = true,
            archived = false
        )

        var updatedModel = ""
        var updatedTotalInst = 0L
        var managedResetUid = false
        var managedPortalEnabled = true
        var deactivatedFlag = false

        composeRule.setContent {
            SmartMobileFinanceTheme {
                CustomerDetailScreen(
                    customer = sampleCustomer,
                    payments = emptyList(),
                    documents = emptyList(),
                    isBusy = false,
                    onBack = {},
                    onLoadDocs = {},
                    onRecordPayment = { _, _, _, _, _ -> },
                    onVerifyPayment = {},
                    onCorrectPayment = { _, _, _ -> },
                    onUpdateCustomer = { _, _, _, _, _, archived -> deactivatedFlag = archived },
                    onEnrollDevice = {},
                    onLockDevice = {},
                    onUnlockDevice = {},
                    onReleaseDevice = {},
                    onSendReminder = {},
                    onUpdateDevice = { _, model, _, _, _, _, _, _ -> updatedModel = model },
                    onUpdatePlan = { totalInst, _, _, _, _ -> updatedTotalInst = totalInst },
                    onManageLogin = { _, resetUid, portalEnabled ->
                        managedResetUid = resetUid
                        managedPortalEnabled = portalEnabled
                    }
                )
            }
        }

        // 1. Edit Device & IMEI
        composeRule.onNodeWithTag("detail_edit_device_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_device_imei_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("edit_device_model_input").performTextReplacement("Galaxy A55 5G")
        composeRule.onNodeWithTag("save_device_imei_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("Galaxy A55 5G", updatedModel)

        // 2. Reschedule Installment Plan
        composeRule.onNodeWithTag("detail_edit_plan_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_installment_plan_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("plan_total_installments_input").performTextReplacement("12")
        composeRule.onNodeWithTag("save_installment_plan_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(12L, updatedTotalInst)

        // 3. Manage Customer Login (Suspend Portal + Reset Bound UID)
        composeRule.onNodeWithTag("detail_manage_login_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("manage_login_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("manage_login_portal_switch").performClick()
        composeRule.onNodeWithTag("manage_login_reset_uid_checkbox").performClick()
        composeRule.onNodeWithTag("save_manage_login_btn").performClick()
        composeRule.waitForIdle()
        assertFalse(managedPortalEnabled)
        assertTrue(managedResetUid)

        // 4. Deactivate Account confirmation dialog
        composeRule.onNodeWithTag("detail_toggle_active_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_deactivate_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_confirm_toggle_active_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(deactivatedFlag)
    }

    @Test
    fun `Admin NotificationsScreen supports Mark All Read and Send Custom Notice`() {
        val sampleCustomer = CustomerRecord(
            id = "c_not_1",
            customerCode = "SMF-2026-4411",
            fullName = "Zainab Bibi",
            customerEmail = "zainab@example.pk"
        )
        val unreadNotif = AppNotification(
            id = "n_1",
            recipientRole = "ADMIN",
            category = "REMINDER",
            title = "Installment Reminder",
            message = "Due soon",
            readStatus = false
        )

        var markedAll = false
        var sentTitle = ""
        var sentMsg = ""

        composeRule.setContent {
            SmartMobileFinanceTheme {
                NotificationsScreen(
                    notificationsState = UiState.Success(listOf(unreadNotif)),
                    onMarkRead = {},
                    isBusy = false,
                    customers = listOf(sampleCustomer),
                    onMarkAllRead = { markedAll = true },
                    onSendCustomNotice = { _, title, msg ->
                        sentTitle = title
                        sentMsg = msg
                    }
                )
            }
        }

        composeRule.onNodeWithTag("admin_mark_all_read_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(markedAll)

        composeRule.onNodeWithTag("admin_send_notice_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_send_notice_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("custom_notice_title_input").performTextInput("Eid Holiday Notice")
        composeRule.onNodeWithTag("custom_notice_message_input").performTextInput("Shop remains closed Friday; pay via JazzCash.")
        composeRule.onNodeWithTag("confirm_send_notice_btn").performClick()
        composeRule.waitForIdle()

        assertEquals("Eid Holiday Notice", sentTitle)
        assertTrue(sentMsg.contains("JazzCash"))
    }

    @Test
    fun `ContactAndPaymentScreen renders updated live BusinessContactConfig`() {
        val customConfig = BusinessContactConfig(
            ownerName = "Shoaib Jameel Custom",
            ownerPhone = "03001112233",
            jazzCashTitle = "Jameel Traders",
            jazzCashNumber = "03019998877",
            easyPaisaTitle = "Shoaib Store",
            easyPaisaNumber = "03451112233"
        )

        composeRule.setContent {
            SmartMobileFinanceTheme {
                ContactAndPaymentScreen(
                    onBack = {},
                    onShowConfirmation = {},
                    contactConfig = customConfig
                )
            }
        }

        composeRule.onNodeWithTag("contact_us_screen").performScrollToNode(hasTestTag("contact_owner_call_btn"))
        composeRule.onNodeWithText("Shoaib Jameel Custom").assertIsDisplayed()
        composeRule.onNodeWithText("+923001112233").assertIsDisplayed()
        composeRule.onNodeWithTag("contact_us_screen").performScrollToNode(hasTestTag("copy_jazzcash_btn"))
        composeRule.onNodeWithText("Jameel Traders").assertIsDisplayed()
        composeRule.onNodeWithText("+923019998877").assertIsDisplayed()
    }

    @Test
    fun `CustomerPortalContent immediately locks out active session when portalAccessEnabled becomes false or archived`() {
        val activeCustomer = CustomerRecord(
            id = "cust_live_1",
            customerCode = "SMF-2026-9901",
            fullName = "Sanaullah Khan",
            customerEmail = "sana@example.pk",
            customerUid = "uid_sana_1",
            portalAccessEnabled = true,
            archived = false
        )
        val liveState = mutableStateOf<UiState<CustomerRecord?>>(UiState.Success(activeCustomer))

        composeRule.setContent {
            SmartMobileFinanceTheme {
                CustomerPortalContent(
                    customerState = liveState.value,
                    paymentsState = UiState.Success(emptyList()),
                    notificationsState = UiState.Success(emptyList()),
                    customerDocs = emptyList(),
                    localDpcStatus = null,
                    statusBanner = null,
                    onClearBanner = {},
                    onAcceptAgreement = {},
                    onRefreshDpc = {},
                    onToggleConsent = { _, _ -> },
                    onSyncGps = {},
                    onMarkAlertRead = {},
                    onSignOut = {}
                )
            }
        }

        composeRule.onNodeWithText("Sanaullah Khan").assertIsDisplayed()

        // Admin suspends portal access while customer session is active
        liveState.value = UiState.Success(activeCustomer.copy(portalAccessEnabled = false))
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Portal Access Deactivated / Suspended").assertIsDisplayed()
        composeRule.onAllNodesWithTag("customer_tab_payments").assertCountEquals(0)
    }

    @Test
    fun `AdminDashboardScreen shows Shopkeeper Plan card without any Super Admin release manager controls`() {
        val profile = ShopkeeperProfile(
            uid = "shop_2",
            billingMode = ShopkeeperProfile.BILLING_MODE_MONTHLY,
            monthlyExpiryLabel = "2026-12-31",
            status = ShopkeeperProfile.STATUS_ACTIVE
        )
        composeRule.setContent {
            SmartMobileFinanceTheme {
                AdminDashboardScreen(
                    customersState = UiState.Success(emptyList()),
                    paymentsState = UiState.Success(emptyList()),
                    unreadNotificationsCount = 0,
                    storageStats = null,
                    metricsCalculator = { _, _ -> AdminDashboardMetrics() },
                    onOpenRegisterCustomer = {},
                    onOpenEnrollmentCenter = {},
                    onOpenReports = {},
                    onOpenNotifications = {},
                    onOpenContactUs = {},
                    onSelectCustomer = {},
                    onSendReminder = {},
                    shopkeeperProfile = profile
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("shopkeeper_plan_status_card"))
        composeRule.onNodeWithTag("shopkeeper_plan_status_card").assertIsDisplayed()
        composeRule.onNodeWithText("Monthly Plan").assertIsDisplayed()
        composeRule.onAllNodesWithTag("dashboard_release_manager_btn").assertCountEquals(0)
    }

    @Test
    fun `PaymentsScreen opens directly on Audit Logs tab when requestedTab is AUDIT`() {
        val sampleLog = com.example.data.model.AuditLog(
            id = "log_1",
            entityType = "PAYMENT",
            entityId = "pay_1",
            action = "PAYMENT_RECORDED",
            summary = "Verified PKR 10,000 receipt",
            actorUid = "admin_1"
        )
        composeRule.setContent {
            SmartMobileFinanceTheme {
                PaymentsScreen(
                    customersState = UiState.Success(emptyList()),
                    paymentsState = UiState.Success(emptyList()),
                    auditLogsState = UiState.Success(listOf(sampleLog)),
                    isBusy = false,
                    onRecordPayment = { _, _, _, _, _, _ -> },
                    onVerifyPayment = { _, _ -> },
                    onCorrectPayment = { _, _, _, _ -> },
                    requestedTab = "AUDIT"
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("PAYMENT_RECORDED").assertIsDisplayed()
        composeRule.onNodeWithText("Verified PKR 10,000 receipt").assertIsDisplayed()
    }

    @Test
    fun `launchActivitySafely catches missing activity handler without crashing`() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val throwingContext = object : android.content.ContextWrapper(baseContext) {
            override fun startActivity(intent: Intent?) {
                throw android.content.ActivityNotFoundException("No Activity found to handle Intent")
            }
        }
        var errorMessage = ""
        val unresolvableIntent = Intent("com.example.nonexistent.ACTION_DO_NOTHING")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val launched = launchActivitySafely(throwingContext, unresolvableIntent) { msg ->
            errorMessage = msg
        }
        assertFalse(launched)
        assertTrue(errorMessage.contains("No compatible app"))
    }

    @Test
    fun `DeviceLockOverlay renders overdue amount, Call Admin action, and Master PIN dialog`() {
        val snapshot = com.example.dca.LocalPolicySnapshot(
            customerId = "cust_lock_1",
            customerFullName = "Usman Raza",
            shopName = "Malik Mobile Zone",
            adminOwnerName = "Shoaib Jameel",
            adminPhone = "03340727275",
            remainingBalancePkr = 45_000L,
            monthlyInstallmentPkr = 15_000L,
            nextPaymentDateEpochMs = System.currentTimeMillis() - (6L * 24L * 60L * 60L * 1000L),
            gracePeriodDays = 2L,
            deviceLockStatus = "LOCKED"
        )

        composeRule.setContent {
            SmartMobileFinanceTheme {
                com.example.ui.lock.DeviceLockOverlay(snapshot = snapshot)
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("device_lock_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("lock_overdue_amount").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Rs. 15,000").assertIsDisplayed()
        composeRule.onNodeWithTag("lock_call_admin_btn").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("lock_admin_pin_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lock_pin_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("lock_pin_input").assertIsDisplayed()
        composeRule.onNodeWithTag("lock_pin_confirm_btn").assertIsDisplayed()
    }

    @Test
    fun `CustomerPortalContent renders Device Protected shield banner`() {
        val sampleCustomer = CustomerRecord(
            id = "cust_shield_1",
            customerCode = "SMF-2026-5050",
            fullName = "Kashif Mahmood",
            mobileBrand = "Oppo",
            mobileModel = "Reno 11",
            imei1 = "352073063322342",
            totalPricePkr = 100_000L,
            downPaymentPkr = 25_000L,
            totalPaidPkr = 50_000L,
            remainingBalancePkr = 50_000L,
            monthlyInstallmentPkr = 12_500L,
            totalInstallments = 6L,
            paidInstallments = 2L,
            financingStatus = "ACTIVE",
            deviceLockStatus = "UNLOCKED",
            agreementSigned = true
        )

        composeRule.setContent {
            SmartMobileFinanceTheme {
                CustomerPortalContent(
                    customerState = UiState.Success(sampleCustomer),
                    paymentsState = UiState.Success(emptyList()),
                    notificationsState = UiState.Success(emptyList()),
                    customerDocs = emptyList(),
                    localDpcStatus = null,
                    statusBanner = null,
                    onClearBanner = {},
                    onAcceptAgreement = {},
                    onRefreshDpc = {},
                    onToggleConsent = { _, _ -> },
                    onSyncGps = {},
                    onMarkAlertRead = {},
                    onSignOut = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_shield_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Device Protected").assertIsDisplayed()
    }

    @Test
    fun `FirebaseInitializer initializes FirebaseApp safely and DeviceControlManager guards Device Owner checks`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(FirebaseInitializer.ensureInitialized(context))
        assertTrue(com.google.firebase.FirebaseApp.getApps(context).isNotEmpty())
        assertFalse(DeviceControlManager(context).isDeviceOwnerApp())
    }

    @Test
    fun `InstallmentCalculator parses Udhaar payloads and reconciles DigiKhata running balances`() {
        val parsed = com.example.data.model.InstallmentCalculator.parseUdhaarPayload("UDHAAR|2500|1760005000000|Screen Protector")
        assertNotNull(parsed)
        assertEquals(2_500L, parsed!!.amountPkr)
        assertEquals(1_760_005_000_000L, parsed.chargeDateEpochMs)
        assertEquals("Screen Protector", parsed.reason)
        assertEquals(null, com.example.data.model.InstallmentCalculator.parseUdhaarPayload("INVALID|100"))

        val customer = CustomerRecord(
            id = "cust_khata_1",
            customerCode = "SMF-2026-7777",
            fullName = "Bilal Khan",
            mobileBrand = "Samsung",
            mobileModel = "Galaxy A55",
            totalPricePkr = 102_500L, // 100,000 sale + 2,500 udhaar
            downPaymentPkr = 20_000L,
            totalPaidPkr = 30_000L,
            remainingBalancePkr = 72_500L,
            totalInstallments = 8L,
            saleDateEpochMs = 1_760_000_000_000L
        )
        val payments = listOf(
            PaymentRecord(
                id = "pay_v",
                receiptNumber = "RCPT-1",
                amountPkr = 10_000L,
                verificationStatus = "VERIFIED",
                paidAtEpochMs = 1_760_002_000_000L
            ),
            PaymentRecord(
                id = "pay_p",
                receiptNumber = "RCPT-2",
                amountPkr = 10_000L,
                verificationStatus = "PENDING_VERIFICATION",
                paidAtEpochMs = 1_760_003_000_000L
            )
        )

        val timeline = com.example.data.model.InstallmentCalculator.buildKhataTimeline(
            customer = customer,
            payments = payments,
            udhaarCharges = listOf(parsed)
        )
        // Newest-first: Udhaar (+2,500 -> 72,500), Pending Jama (not credited -> 70,000), Verified Jama (-10,000 -> 70,000), Down (-20,000 -> 80,000), Sale (+100,000 -> 100,000)
        assertEquals(5, timeline.size)
        assertEquals(com.example.data.model.KhataEntryType.UDHAAR, timeline[0].type)
        assertEquals(72_500L, timeline[0].runningBalancePkr)
        assertEquals(70_000L, timeline[1].runningBalancePkr) // Pending did not reduce running balance
        assertEquals(70_000L, timeline[2].runningBalancePkr)
        assertEquals(80_000L, timeline[3].runningBalancePkr)
        assertEquals(com.example.data.model.KhataEntryType.SALE_OPENING, timeline[4].type)
        assertEquals(100_000L, timeline[4].runningBalancePkr)
    }

    @Test
    fun `InstallmentCalculator computes explicit date schedules, CNIC formatting, and portal emails`() {
        assertEquals("35202-1234567-1", InstallmentCalculator.formatCnicAuto("3520212345671"))
        assertTrue(InstallmentCalculator.isValidCnic("35202-1234567-1"))
        assertFalse(InstallmentCalculator.isValidCnic("35202-123"))

        assertEquals(
            "smf.923001234567@portal.smartmobilefinance.pk",
            InstallmentCalculator.buildPhonePortalEmail("03001234567")
        )

        val startDate = LocalDate.of(2026, 6, 15)
        val endDate = LocalDate.of(2026, 11, 15)
        val plan = InstallmentCalculator.calculatePlanWithExplicitDates(
            totalPricePkr = 120_000L,
            downPaymentPkr = 30_000L,
            durationMonths = 6,
            firstStartDate = startDate,
            finalEndDate = endDate,
            dueTime = LocalTime.of(10, 30)
        )
        assertEquals(90_000L, plan.financedPrincipalPkr)
        assertEquals(15_000L, plan.monthlyInstallmentPkr)
        assertEquals(6L, plan.totalInstallments)
        assertEquals(startDate, InstallmentCalculator.epochMsToLocalDate(plan.nextPaymentDateEpochMs))
        assertEquals(endDate, InstallmentCalculator.epochMsToLocalDate(plan.finalPaymentDateEpochMs))
    }

    @Test
    fun `SignaturePadCard switches to Thumb Angootha tab and generates crisp stamped thumbprint`() {
        val stamped = generateStampedThumbprintBitmap(customerCnic = "35202-1234567-1")
        assertTrue(stamped.width > 100 && stamped.height > 100)

        composeRule.setContent {
            SmartMobileFinanceTheme {
                SignaturePadCard(
                    customerCnic = "35202-1234567-1",
                    onConfirmSignature = {}
                )
            }
        }

        composeRule.onNodeWithTag("signature_tab_thumb").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("screen_thumb_capture_box").assertIsDisplayed()
        composeRule.onNodeWithTag("thumb_camera_scan_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("thumb_gallery_pick_btn").assertIsDisplayed()
    }

    @Test
    fun `DeviceEnrollmentCenterScreen renders QR code, defaults to GitHub APK URL, and persists QR and Wi-Fi settings`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var savedQrConfig: com.example.data.model.QrProvisioningConfig? = null

        composeRule.setContent {
            SmartMobileFinanceTheme {
                DeviceEnrollmentCenterScreen(
                    customersState = UiState.Success(emptyList()),
                    dcaLogsState = UiState.Success(emptyList()),
                    dcaConfig = null,
                    isBusy = false,
                    onMarkQrGenerated = {},
                    onEnrollDevice = {},
                    onLockDevice = { _, _ -> },
                    onUnlockDevice = { _, _ -> },
                    onReleaseDevice = {},
                    onSaveDcaConfig = { _, _, _, _, _ -> },
                    onSaveQrProvisioningConfig = { savedQrConfig = it }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("device_owner_qr_image").assertIsDisplayed()
        composeRule.onNodeWithTag("share_save_qr_btn").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("qr_mode_package_chip").performScrollTo().performClick()
        composeRule.onNodeWithTag("qr_checksum_input").performScrollTo().performTextInput("AbCdEf123456")
        composeRule.onNodeWithTag("qr_wifi_ssid_input").performScrollTo().performTextInput("MalikShop5G")
        composeRule.onNodeWithTag("qr_wifi_password_input").performScrollTo().performTextInput("ShopPass99")
        composeRule.onNodeWithTag("save_qr_config_btn").performScrollTo().performClick()
        composeRule.waitForIdle()

        val captured = savedQrConfig
        assertNotNull(captured)
        captured!!
        assertEquals(
            "https://github.com/tiktokautomation76755-png/malik-mobile-zone/releases/download/v1.0.0/app-release.apk",
            captured.apkDownloadUrl
        )
        assertTrue(captured.usePackageChecksum)
        assertEquals("AbCdEf123456", captured.checksum)
        assertEquals("MalikShop5G", captured.wifiSsid)
        assertEquals("ShopPass99", captured.wifiPassword)

        val reloaded = DpcLocalPolicyStore(context).readQrProvisioningConfig()
        assertEquals(captured.apkDownloadUrl, reloaded.apkDownloadUrl)
        assertEquals("MalikShop5G", reloaded.wifiSsid)
        assertEquals("ShopPass99", reloaded.wifiPassword)
        assertTrue(reloaded.usePackageChecksum)
    }

    @Test
    fun `CustomerRegistrationScreen forwards entered 6-digit portalPin through onSubmitWithExtras`() {
        var capturedPin = ""
        composeRule.setContent {
            SmartMobileFinanceTheme {
                CustomerRegistrationScreen(
                    isBusy = false,
                    onBack = {},
                    onSubmit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onSubmitWithExtras = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, portalPin ->
                        capturedPin = portalPin
                    }
                )
            }
        }

        composeRule.onNodeWithTag("reg_full_name").performScrollTo().performTextInput("Tariq Mahmood")
        composeRule.onNodeWithTag("reg_father_name").performScrollTo().performTextInput("Jameel Ahmed")
        composeRule.onNodeWithTag("reg_primary_phone").performScrollTo().performTextInput("03001234567")
        composeRule.onNodeWithTag("reg_otp_pin_input").performScrollTo().performTextInput("654321")
        composeRule.onNodeWithTag("reg_cnic").performScrollTo().performTextInput("35202-1234567-1")
        composeRule.onNodeWithTag("reg_address").performScrollTo().performTextInput("Hall Road Lahore")
        composeRule.onNodeWithTag("reg_step_next_1").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reg_brand").performScrollTo().performTextInput("Samsung")
        composeRule.onNodeWithTag("reg_model").performScrollTo().performTextInput("Galaxy A55")
        composeRule.onNodeWithTag("reg_imei1").performScrollTo().performTextInput("352073063322342")
        composeRule.onNodeWithTag("reg_serial").performScrollTo().performTextInput("SER7788")
        composeRule.onNodeWithTag("reg_total_price").performScrollTo().performTextInput("95000")
        composeRule.onNodeWithTag("reg_down_payment").performScrollTo().performTextInput("25000")
        composeRule.onNodeWithTag("reg_duration_months").performScrollTo().performTextInput("6")
        composeRule.onNodeWithTag("reg_step_next_2").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("submit_customer_registration").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("654321", capturedPin)
    }

    @Test
    fun `AdminSettingsScreen persists ShopReminderSettings and excludes all Super Admin controls`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val policyStore = DpcLocalPolicyStore(context)
        val savedSettings = ShopReminderSettings(
            shopContactPhone = "03009998877",
            autoSendSimReminders = true,
            whatsappRemindersEnabled = true,
            remindDaysBeforeDue = 3,
            remindOnDueDate = true,
            remindOnOverdue = true
        )
        policyStore.saveShopReminderSettings(savedSettings)
        val restored = policyStore.readShopReminderSettings()
        assertEquals("03009998877", restored.shopContactPhone)
        assertTrue(restored.autoSendSimReminders)
        assertEquals(3, restored.remindDaysBeforeDue)

        composeRule.setContent {
            SmartMobileFinanceTheme {
                AdminSettingsScreen(
                    currentAdminUid = "uid_shopkeeper",
                    currentAdminEmail = "shop@example.pk",
                    adminsState = UiState.Success(emptyList()),
                    businessContact = BusinessContactConfig(),
                    isBusy = false,
                    onBack = {},
                    onSaveOwnProfile = { _, _, _ -> },
                    onSaveBusinessContact = {},
                    onOpenContactPreview = {},
                    onOpenReports = {},
                    onOpenAuditLogs = {},
                    onOpenDcaConfig = {}
                )
            }
        }

        composeRule.onNodeWithTag("admin_settings_screen").performScrollToNode(hasTestTag("shop_reminder_settings_card"))
        composeRule.onNodeWithTag("shop_reminder_settings_card").assertIsDisplayed()
        composeRule.onAllNodesWithTag("master_sms_gateway_switch").assertCountEquals(0)
        composeRule.onAllNodesWithTag("add_staff_admin_btn").assertCountEquals(0)
    }

    @Test
    fun `AuthScreen exposes only Shopkeeper and Customer login options`() {
        composeRule.setContent {
            SmartMobileFinanceTheme {
                AuthScreen()
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("role_hint_admin").assertIsDisplayed()
        composeRule.onNodeWithTag("role_hint_customer").assertIsDisplayed()
        composeRule.onNodeWithTag("forgot_password_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Shopkeeper").assertIsDisplayed()
        composeRule.onNodeWithText("Customer").assertIsDisplayed()
        composeRule.onAllNodesWithText("Super Admin").assertCountEquals(0)

        val mapped = com.example.ui.auth.mapFirebaseAuthError(
            com.google.firebase.auth.FirebaseAuthException(
                "ERROR_INVALID_CREDENTIAL",
                "The supplied auth credential is incorrect, malformed or has expired."
            )
        )
        assertTrue(mapped.contains("Incorrect email or password"))
        assertTrue(mapped.contains("Forgot Password"))
    }

    @Test
    fun `ShopkeeperSuspendedScreen and ShopkeeperTopUpDialog render blocking states with +92 support helpline`() {
        val showSuspended = mutableStateOf(true)
        composeRule.setContent {
            SmartMobileFinanceTheme {
                if (showSuspended.value) {
                    ShopkeeperSuspendedScreen(
                        shopName = "Malik Mobile Zone",
                        supportPhone = "03001234567",
                        onRefreshStatus = {},
                        onSignOut = {}
                    )
                } else {
                    ShopkeeperTopUpDialog(
                        prompt = ShopkeeperTopUpPrompt(
                            title = "Top Up Tokens Required",
                            message = "Your remaining lock tokens have reached 0.",
                            supportPhone = "03001234567",
                            billingMode = ShopkeeperProfile.BILLING_MODE_TOKENS,
                            remainingTokens = 0L,
                            monthlyExpiryLabel = ""
                        ),
                        onDismiss = {},
                        onCallAdmin = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("shopkeeper_suspended_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Account Suspended — Contact Admin").assertIsDisplayed()
        composeRule.onNodeWithTag("suspended_support_phone").assertIsDisplayed()
        composeRule.onNodeWithText("+923001234567").assertIsDisplayed()

        composeRule.runOnUiThread {
            showSuspended.value = false
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("shopkeeper_topup_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Top Up Tokens Required").assertIsDisplayed()
        composeRule.onNodeWithText("+923001234567").assertIsDisplayed()
    }

    @Test
    fun `ImageCompressor scales 2400x1800 noisy photo under 220KB and creates valid FileProvider camera URI`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cameraUri = com.example.util.ImageCompressor.createTempCameraPhotoUri(context, "customer_photo")
        assertNotNull(cameraUri)
        assertTrue(cameraUri.toString().contains("${context.packageName}.fileprovider"))

        val tempFile = File(context.cacheDir, "high_res_50mp_sim.png")
        val noisyBmp = Bitmap.createBitmap(2400, 1800, Bitmap.Config.ARGB_8888)
        val rng = java.util.Random(42L)
        val rowPixels = IntArray(2400)
        for (y in 0 until 1800 step 4) {
            for (x in 0 until 2400) {
                rowPixels[x] = android.graphics.Color.rgb(rng.nextInt(256), rng.nextInt(256), rng.nextInt(256))
            }
            noisyBmp.setPixels(rowPixels, 0, 2400, 0, y, 2400, 1)
        }
        ByteArrayOutputStream().use { out ->
            noisyBmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            tempFile.writeBytes(out.toByteArray())
        }
        noisyBmp.recycle()

        val result = com.example.util.ImageCompressor.compressUriToBase64(context, Uri.fromFile(tempFile))
        assertTrue("Expected compression success, got: ${result.exceptionOrNull()}", result.isSuccess)
        val dataUri = result.getOrThrow()
        assertTrue(dataUri.startsWith(com.example.util.ImageCompressor.JPEG_DATA_URI_PREFIX))
        assertTrue(
            "Expected Base64 Data-URI < 220KB, actual=${dataUri.length}",
            dataUri.length < com.example.util.ImageCompressor.MAX_BASE64_OUTPUT_BYTES
        )
        val decoded = com.example.util.ImageCompressor.decodeBase64ToBitmap(dataUri)
        assertNotNull(decoded)
        assertTrue(decoded!!.width <= 800 && decoded.height <= 800)
        decoded.recycle()
        tempFile.delete()
    }

    @Test
    fun `KycPhotoCaptureCard and CustomerRegistrationScreen display Camera and Gallery pickers with Compressed & Ready badge`() {
        val readyState = mutableStateOf<String?>(null)
        composeRule.setContent {
            SmartMobileFinanceTheme {
                com.example.ui.components.KycPhotoCaptureCard(
                    title = "Customer Photo",
                    slotTag = "test_customer_photo",
                    icon = Icons.Default.Check,
                    selectedUri = null,
                    compressedBase64 = readyState.value,
                    onImageCaptured = { _, _ -> },
                    onRemoveImage = { readyState.value = null }
                )
            }
        }

        composeRule.onNodeWithTag("kyc_camera_btn_test_customer_photo").assertIsDisplayed()
        composeRule.onNodeWithTag("kyc_gallery_btn_test_customer_photo").assertIsDisplayed()
        composeRule.onAllNodesWithTag("kyc_ready_badge_test_customer_photo").assertCountEquals(0)

        composeRule.runOnUiThread {
            readyState.value = com.example.util.ImageCompressor.JPEG_DATA_URI_PREFIX + "AAAA"
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kyc_ready_badge_test_customer_photo").assertIsDisplayed()
        composeRule.onNodeWithTag("kyc_remove_btn_test_customer_photo").assertIsDisplayed()
    }

    @Test
    fun `CustomerRegistrationScreen displays all four Camera and Gallery KYC slots including Guarantor Photo`() {
        composeRule.setContent {
            SmartMobileFinanceTheme {
                CustomerRegistrationScreen(
                    isBusy = false,
                    onBack = {},
                    onSubmit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("kyc_camera_btn_customer_photo").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("kyc_gallery_btn_customer_photo").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("kyc_camera_btn_cnic_front").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("kyc_gallery_btn_cnic_back").performScrollTo().assertIsDisplayed()

        // Fill valid Step 1 fields to advance to Step 2 where Guarantor Photo & dates live
        composeRule.onNodeWithTag("reg_full_name").performScrollTo().performTextInput("Sana Ullah")
        composeRule.onNodeWithTag("reg_father_name").performScrollTo().performTextInput("Abdul Karim")
        composeRule.onNodeWithTag("reg_primary_phone").performScrollTo().performTextInput("03001234567")
        composeRule.onNodeWithTag("reg_cnic").performScrollTo().performTextInput("35202-1234567-1")
        composeRule.onNodeWithTag("reg_address").performScrollTo().performTextInput("Faisalabad Road")
        composeRule.onNodeWithTag("reg_step_next_1").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("kyc_camera_btn_guarantor_photo").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("kyc_gallery_btn_guarantor_photo").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("reg_sale_date_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("reg_start_date_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("reg_end_date_btn").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `AdminSettingsScreen manages Shop Logo, Collectors, and Staff without Super Admin controls`() {
        var savedCollectors: List<String> = emptyList()
        var createdStaffEmail = ""
        var revokedStaffUid = ""
        val staffMember = AdminUser(
            uid = "staff_1",
            ownerUid = "owner_1",
            email = "sales@shop.pk",
            displayName = "Imran Sales",
            role = "STAFF"
        )
        composeRule.setContent {
            SmartMobileFinanceTheme {
                AdminSettingsScreen(
                    currentAdminUid = "owner_1",
                    currentAdminEmail = "owner@shop.pk",
                    adminsState = UiState.Success(listOf(staffMember)),
                    businessContact = BusinessContactConfig(
                        shopName = "Malik Mobile Zone",
                        collectors = listOf("Usman")
                    ),
                    isBusy = false,
                    onBack = {},
                    onSaveOwnProfile = { _, _, _ -> },
                    onSaveBusinessContact = {},
                    onOpenContactPreview = {},
                    onOpenReports = {},
                    onOpenAuditLogs = {},
                    onOpenDcaConfig = {},
                    onSaveCollectors = { savedCollectors = it },
                    onCreateStaffAccount = { _, email, _ -> createdStaffEmail = email },
                    onRevokeStaffAccount = { revokedStaffUid = it.uid }
                )
            }
        }

        composeRule.onNodeWithTag("admin_settings_screen").performScrollToNode(hasTestTag("settings_shop_logo_card"))
        composeRule.onNodeWithTag("settings_shop_logo_upload_btn").assertIsDisplayed()

        composeRule.onNodeWithTag("admin_settings_screen").performScrollToNode(hasTestTag("settings_collectors_card"))
        composeRule.onNodeWithTag("settings_collector_input").performTextInput("Bilal")
        composeRule.onNodeWithTag("settings_add_collector_btn").performClick()
        composeRule.onNodeWithTag("settings_save_collectors_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("Usman", "Bilal"), savedCollectors)

        composeRule.onNodeWithTag("admin_settings_screen").performScrollToNode(hasTestTag("settings_staff_card"))
        composeRule.onNodeWithTag("settings_remove_staff_staff_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("staff_1", revokedStaffUid)

        composeRule.onNodeWithTag("settings_staff_name_input").performScrollTo().performTextInput("Kamran")
        composeRule.onNodeWithTag("settings_staff_email_input").performScrollTo().performTextInput("kamran@shop.pk")
        composeRule.onNodeWithTag("settings_staff_password_input").performScrollTo().performTextInput("secret123")
        composeRule.onNodeWithTag("settings_create_staff_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("kamran@shop.pk", createdStaffEmail)
        composeRule.onAllNodesWithText("Super Admin").assertCountEquals(0)
    }

    @Test
    fun `DeviceLockOverlay renders custom shop logo when configured`() {
        val tinyBmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val baos = java.io.ByteArrayOutputStream()
        tinyBmp.compress(Bitmap.CompressFormat.JPEG, 70, baos)
        val dataUri = com.example.util.ImageCompressor.JPEG_DATA_URI_PREFIX +
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

        composeRule.setContent {
            SmartMobileFinanceTheme {
                com.example.ui.lock.DeviceLockOverlay(
                    snapshot = com.example.dca.LocalPolicySnapshot(
                        shopName = "Malik Mobile Zone",
                        adminPhone = "03001234567",
                        overdueAmountPkr = 12_000L,
                        isLocked = true,
                        shopLogoBase64 = dataUri
                    )
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lock_shop_logo").assertIsDisplayed()
        composeRule.onNodeWithTag("lock_overdue_amount").assertIsDisplayed()
    }

    @Test
    fun `AdminAnnouncementDialog displays title message buttons and persists dismissed updatedAt`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val policyStore = DpcLocalPolicyStore(context)
        val firstAnnouncement = com.example.data.model.AdminAnnouncementConfig(
            enabled = true,
            title = "Important Update",
            message = "Server maintenance tonight at 11 PM.",
            updatedAt = "1700000001000"
        )
        val updatedAnnouncement = firstAnnouncement.copy(
            message = "Maintenance completed!",
            updatedAt = "1700000002000"
        )

        var dismissed = false
        composeRule.setContent {
            SmartMobileFinanceTheme {
                com.example.ui.admin.AdminAnnouncementDialog(
                    announcement = firstAnnouncement,
                    supportPhone = "03001234567",
                    onDismiss = {
                        policyStore.saveDismissedAnnouncementVersion(firstAnnouncement.dismissKey)
                        dismissed = true
                    }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_announcement_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Important Update").assertIsDisplayed()
        composeRule.onNodeWithText("Server maintenance tonight at 11 PM.").assertIsDisplayed()
        composeRule.onNodeWithTag("announcement_whatsapp_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("announcement_ok_btn").performClick()
        composeRule.waitForIdle()

        assertTrue(dismissed)
        assertEquals("1700000001000", policyStore.readDismissedAnnouncementVersion())
        assertTrue(updatedAnnouncement.dismissKey != policyStore.readDismissedAnnouncementVersion())
    }
}
