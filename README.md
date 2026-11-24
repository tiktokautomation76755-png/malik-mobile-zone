# Smart Mobile Finance (Pakistan)

Single-APK Android application (Kotlin + Jetpack Compose + Material 3 + Firebase) for managing mobile phone installment sales, automated PKR balance calculations, Device Control & Enterprise provisioning (DPC/DCA), GPS consent-based fleet tracking, and official customer support & wallet payments.

---

## Core Architecture & Roles

- **Single Application, Role-Aware Routing (`MainActivity.kt`)**:
  - Uses Google Sign-In via Jetpack `CredentialManager` (`AuthScreen.kt`) with Firebase Authentication.
  - Dynamically detects whether the authenticated user is **Admin** or **Customer** using Firestore role lookup (`FinanceRepository.resolveUserRole()`).
  - Enforces strict role & tenant isolation on the backend via `firestore.rules`.
- **Admin Portal (`AdminShell.kt`, `AdminDashboardScreen.kt`, `AdminViewModel.kt`)**:
  - Portfolio & Fleet KPIs (Total Customers, Active Customers, Total Sales Revenue, Down Payments, Payments Received, Remaining Balance, Today's/Upcoming/Overdue/Completed Installments, Active/Locked/Released Devices).
  - Customer registration with KYC photo & CNIC capture via Android Photo Picker (`PickVisualMedia`), Base64 compression, and 15-digit GSMA Luhn IMEI validation.
  - Atomic Firestore transactions for installment payment recording, verification, correction, and automatic balance/status updates.
  - Android Device Owner QR enrollment payload generation (`QrProvisioningGenerator`), local DPC (`DevicePolicyManager`) lock/unlock/release coordination, consent-based GPS tracking, and PDF/Excel report exports.
- **Customer Portal (`CustomerPortalScreen.kt`, `CustomerViewModel.kt`)**:
  - Live financing summary, payment receipt ledger & PDF export, electronic financing agreement signing, device control status, consent-based GPS sharing, and notifications.

---

## Navigation & Motion System (`AppMotion.kt`, `SharedComponents.kt`)

1. **Full Navigation Back Stack**:
   - Both `AdminShell` and `CustomerPortalContent` use Jetpack Navigation Compose (`NavHost`) so the Android system Back button navigates step-by-step through previously visited screens instead of exiting immediately.
2. **Smooth Screen Transitions & Interactive Polish**:
   - Unified slide + fade + subtle scale transitions (`AppMotion.navEnterTransition`, `navExitTransition`, `navPopEnterTransition`, `navPopExitTransition`) across forward and pop navigation, plus `AnimatedContent` transitions at root authentication/role resolution.
   - Branded pulsing loading indicators (`BrandLoadingView`) across loading states.
   - Spring-based tactile press scale feedback (`Modifier.subtlePressScale()`) on primary interactive cards and action buttons.
3. **Accidental Exit Prevention**:
   - Pressing Android Back on any root landing screen (`AdminDashboardScreen`, `CustomerPortalContent` Home, `AuthScreen`, `UnlinkedCustomerScreen`, or root error state) presents an `ExitConfirmationDialog` (`"Exit Smart Mobile Finance?"` with **Stay** and **Exit App** actions).

---

## Contact Us & Official Payment Accounts (`ContactAndPaymentScreen.kt`)

Accessible from **both** the main Dashboard card and the Top App Bar navigation menu icon (`ContactPhone`) in both the Admin and Customer portals.

### Business Owner Support
- **Owner Name**: Shoaib Jameel
- **Contact Number**: `03340727275` *(clickable phone row & **Call Now** button launch `Intent.ACTION_DIAL` with `tel:03340727275`)*

### Official Installment Wallet Accounts
- **JazzCash**
  - **Account Title**: Muhammad Jameel
  - **Account Number**: `03017431791`
- **Easypaisa**
  - **Account Title**: Shoaib Jameel
  - **Account Number**: `03157947021`

Each payment wallet is displayed in a distinct, responsive Material 3 card (`BoxWithConstraints`: side-by-side on `>= 600.dp` tablets/foldables, stacked on phones) with an individual **Copy** button that copies the account number to `ClipboardManager` and displays both an inline confirmation banner and a snackbar message.

---

## Customer Protection, Disputes & Security

- Security rules (`firestore.rules`) and schema blueprint (`firebase-blueprint.json`) enforce server-verified Admin and Customer tenant isolation, atomic balance transactions, non-destructive archival (`allow delete: if false`), and immutable audit/KYC records. See `walkthrough.md` for full security verification traces.
- **Dispute & Manual Review Workflow**: Customers can flag any payment receipt, balance, or device lock for review (`CustomerPortalScreen.kt`), routing a `DISPUTE_REVIEW` alert to the Admin (`NotificationsScreen` in `PaymentsAndReportsScreens.kt`) for manual resolution (`DISPUTE_RESOLVED` customer alert + immutable `DISPUTE_REVIEWED` audit entry).
- **Play-Compliant Privacy & Secrets**: Prominent background location disclosure before Android 10+ background permission prompts; adaptive CNIC/KYC JPEG compression within Firestore's 450 KB field limit; external DCA API credentials managed via `.env` / Secrets Panel (`DCA_API_BASE_URL` and `DCA_API_KEY` in `.env.example`).

---

## Verification

- **Build**: Verified with `compile_applet` (Gradle Kotlin DSL).
- **Unit & Robolectric Compose UI Tests**: `gradle :app:testDebugUnitTest` (20 tests: 8 unit + 12 Robolectric UI/Android tests) covering installment math, unarchive status restoration, GSMA IMEI validation, QR provisioning, DPC guardrails, GPS permission checks, Excel/FileProvider exports, KYC compression, `ContactAndPaymentScreen` dial & clipboard copy confirmation, `CustomerPortalContent` backstack + `ExitConfirmationDialog`, Customer Dispute submission, Admin Manual Dispute review, and `AdminDashboardScreen` Contact Us navigation.
- **Firestore Security Rules Emulator Tests**: `firestore.test.js` (`6/6` tests passing against Firestore Emulator).
