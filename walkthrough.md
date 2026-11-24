# Security Summary

**Reviewed Files**: 34
**Issues Resolved**: 11

### Issues Resolved
| Area | File | Line | What Was Happening | Impact | Status | How It Was Fixed |
|---|---|---|---|---|---|---|
| Active-Session Portal Suspension Bypass | `app/src/main/java/com/example/ui/customer/CustomerPortalScreen.kt` | 225 | If an Admin suspended `portalAccessEnabled = false` or deactivated (`archived = true`) a customer while their portal was open, live snapshot updates left the full portal accessible until app restart. | High | Fixed | Added real-time `cust.archived || !cust.portalAccessEnabled` checks inside `CustomerPortalContent` and hid portal navigation bars so suspended accounts immediately lock to `UnlinkedCustomerScreen(isSuspended = true)`. |
| Primary Owner Downgrade & Notification Spoofing | `firestore.rules` | 255 | Secondary `OWNER` admins could update the primary owner's (`malikshaheen76755@gmail.com`) role/email, and non-admins could create arbitrary `ADMIN` notifications outside `DISPUTE_REVIEW`. | High | Fixed | Locked `existing().email == 'malikshaheen76755@gmail.com'` so `role` remains `OWNER` and email cannot be changed; restricted customer-created notifications strictly to unread `DISPUTE_REVIEW` items. Deployed via `DeployRules`. |
| Overpayment & Post-Correction Status Drift | `app/src/main/java/com/example/data/repository/FinanceRepository.kt` | 697 | Recording or verifying a payment exceeding `remainingBalancePkr` created receipt/ledger divergence, and downward corrections did not recompute overdue status. | High | Fixed | Enforced transactional `amountPkr <= remainingBalancePkr` checks across `recordInstallmentPayment`, `verifyPendingPayment`, and `RecordPaymentDialog`, and recomputed `financingStatus`/`overdueAmountPkr` in `correctPaymentEntry`. |
| Staff Privilege Flash During Admin Settings Load | `app/src/main/java/com/example/ui/admin/AdminSettingsScreen.kt` | 94 | Non-bootstrapped admins briefly defaulted to `OWNER` role while `adminsState` was loading, exposing Owner-only Staff Management UI controls. | Medium | Fixed | Changed fallback role to `"STAFF"` unless the signed-in email matches the bootstrapped owner or resolved `OWNER` document. |
| Broken Audit Logs Shortcut Navigation | `app/src/main/java/com/example/ui/admin/AdminShell.kt` | 491 | Tapping "Audit Logs" from Admin Settings opened the Payments Ledger defaulted to the `"ALL"` tab instead of `"AUDIT"`. | Medium | Fixed | Added `requestedTab` routing from `AdminSettingsScreen` -> `AdminShell` -> `PaymentsScreen` to open the `"AUDIT"` tab directly. |
| Uncaught External Intent Launch Crashes | `app/src/main/java/com/example/ui/components/SharedComponents.kt` | 68 | Bare `context.startActivity` calls for phone dialer, Google Maps geo URIs, PDF/Excel shares, and Device Admin intents could crash with `ActivityNotFoundException` if no handler app was installed. | Medium | Fixed | Introduced `launchActivitySafely` catching `ActivityNotFoundException` and `SecurityException` across all Admin, Customer, and Contact screens with snackbar feedback. |
| Secondary Phone Clear Persistence | `app/src/main/java/com/example/data/repository/FinanceRepository.kt` | 504 | Clearing `secondaryPhone` in Edit Customer Profile omitted the field from the update map, leaving the old secondary phone persisted. | Low | Fixed | Explicitly wrote `secondaryPhone?.trim().orEmpty()` on customer profile updates. |
| Customer Self-Update Access Control | `firestore.rules` | 262 | Earlier rule revision permitted customers to modify `enrollmentStatus` and `uninstallProtected` on their own document. | High | Fixed | Removed `enrollmentStatus` and `uninstallProtected` from `isCustomerSelfUpdate()` and `isValidCustomerSelfFields()` so only verified Admins can change management release or uninstall-lock flags. |
| Unencrypted Device Backup Exposure | `app/src/main/AndroidManifest.xml` | 12 | `android:allowBackup` defaulted to enabled, allowing local ADB or cloud backups of cached financial state and temporary exported PDFs/Excel files. | Medium | Fixed | Set `android:allowBackup="false"` on `<application>` while retaining strict `backup_rules.xml` and `data_extraction_rules.xml` exclusions. |
| Non-Atomic Payment & Double-Verification Risk | `app/src/main/java/com/example/data/repository/FinanceRepository.kt` | 804 | Recording, verifying, and correcting payments previously risked stale read-modify-write balance updates. | High | Fixed | Converted verified recording, pending verification, and payment correction into atomic Firestore transactions (`db.runTransaction`). |
| Cross-Device Local DPC Lock/Release Dispatch | `app/src/main/java/com/example/ui/admin/AdminViewModel.kt` | 595 | Invoking local DPC lock or release from the Admin dashboard risked running `DevicePolicyManager` on the Admin's own device. | High | Fixed | Admin actions sync `LOCKED`/`RELEASED` state via Firestore, while `CustomerViewModel.refreshLocalDpcStatus` enforces lock, uninstall-block, and clean Device Owner release on the Customer's handset only. |

### Safeguards Verified
| Area | File | How It's Protected |
|---|---|---|
| Role & Tenant Isolation | `firestore.rules` | Enforces verified Admin (`email_verified == true`) and customer UID/email ownership on every read and write, blocks unauthenticated access, prohibits client deletes across customers/payments/documents/audit logs, and isolates Customer A from Customer B records (`customers`, `documents`, `payments`, `dca_logs`, `notifications`). |
| Authentication Flow | `app/src/main/java/com/example/ui/auth/AuthScreen.kt` | Uses real Google Sign-In via Jetpack Credential Manager (`GetSignInWithGoogleOption` & `GetGoogleIdOption`) without anonymous auth or hardcoded admin passwords. |
| API Keys & Secrets | `.env.example`, `app/build.gradle.kts` | Injects `DCA_API_BASE_URL` and `DCA_API_KEY` via Secrets Gradle Plugin (`BuildConfig`) using placeholder defaults; `DcaExternalGateway` returns `NotConfigured` when unprovisioned. |
| Photo & Document Uploads | `app/src/main/java/com/example/ui/admin/CustomerRegistrationSheet.kt` | Uses the zero-permission Android Photo Picker (`PickVisualMedia`) and downscales images on `Dispatchers.IO` under 450 KB before Base64 storage. |
| Hardware Location Consent | `app/src/main/java/com/example/location/LocationTrackingManager.kt` | Explicitly checks `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` runtime permissions and user consent before reading `FusedLocationProviderClient`. |
| Temporary File Sharing | `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/file_paths.xml` | Exposes generated PDF/Excel reports strictly via non-exported `FileProvider` scoped to the `exports/` cache subdirectory. |

## PoC Verification

### Real-Time Customer Portal Suspension Lockout
#### Summary
| Field | Value |
|---|---|
| Issue Type | Missing Reactive Access-Control Enforcement in Active UI Session |
| Impact | High |
| Affected File | `app/src/main/java/com/example/ui/customer/CustomerPortalScreen.kt:225,377` |
| Test Scenario | Customer is logged into `CustomerPortalContent` while Admin updates `portalAccessEnabled = false` on their customer record |

#### How It Was Fixed
Added an active status gate `activeCustomer = customer?.takeIf { !it.archived && it.portalAccessEnabled }` for top/bottom chrome and rendered `UnlinkedCustomerScreen(..., isSuspended = true)` whenever `cust.archived || !cust.portalAccessEnabled`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Firestore realtime listener updates `customerState` with `portalAccessEnabled = false` | Recomposition triggers in `CustomerPortalContent` |
| 2 | `activeCustomer` evaluates to `null` (`CustomerPortalScreen.kt:225`) | `showPortalChrome` hides top bar actions and bottom/rail tabs |
| 3 | `UiState.Success` branch hits `else if (cust.archived || !cust.portalAccessEnabled)` (`CustomerPortalScreen.kt:377`) | **Locked to Suspended Screen Immediately** (verified in Robolectric test) |

#### Conclusion
**Fix Verified** - Active customer sessions revoke portal access immediately upon suspension or deactivation without requiring an app restart.

---

### Primary Owner Immutability & Cross-Customer Isolation in Firestore Rules
#### Summary
| Field | Value |
|---|---|
| Issue Type | Insufficient Privilege Protection on `/admins` & Notification Category Rules |
| Impact | High |
| Affected File | `firestore.rules:255,408` |
| Test Scenario | Secondary `OWNER` attempts to demote primary owner `malikshaheen76755@gmail.com`; Customer A attempts to read Customer B's `/payments`, `/documents`, `/dca_logs`, `/notifications` or spoof non-dispute `ADMIN` notification |

#### How It Was Fixed
Locked `existing().email == 'malikshaheen76755@gmail.com'` to `role == 'OWNER'` and immutable `email`, and restricted customer notification creation strictly to `category == 'DISPUTE_REVIEW' && readStatus == false`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Secondary `OWNER` sends `update` setting `role: "STAFF"` on primary owner doc (`firestore.rules:255`) | Condition `existing().email != 'malikshaheen76755@gmail.com' \|\| incoming().role == 'OWNER'` returns `false` -> **PERMISSION_DENIED** |
| 2 | Customer A queries Customer B's `payments`, `documents`, `dca_logs`, or `notifications` (`firestore.rules:324,341,384,402`) | Ownership check (`customerUid == request.auth.uid`) fails -> **PERMISSION_DENIED** |
| 3 | Customer A submits a forged `DEVICE_UNLOCKED` notification (`firestore.rules:408`) | `incoming().category == 'DISPUTE_REVIEW'` fails -> **PERMISSION_DENIED** (verified in 10/10 Firestore emulator rule tests) |

#### Conclusion
**Fix Verified** - Deployed updated `firestore.rules` via `DeployRules` after passing all 10 emulator security test suites.

---

### Overpayment Rejection & Payment Correction Re-Evaluation
#### Summary
| Field | Value |
|---|---|
| Issue Type | Missing Balance Cap Validation & Stale Post-Correction Overdue Status |
| Impact | High |
| Affected File | `app/src/main/java/com/example/data/repository/FinanceRepository.kt:697,818,867` |
| Test Scenario | Admin records or verifies a payment greater than `remainingBalancePkr`, or corrects a receipt amount downward/upward |

#### How It Was Fixed
Added transactional balance cap validation (`amountPkr > liveCust.remainingBalancePkr`) in `recordInstallmentPayment` and `verifyPendingPayment`, UI cap check in `RecordPaymentDialog`, and full `computeOverdueStatus` recalculation inside `correctPaymentEntry`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `recordInstallmentPayment` or `verifyPendingPayment` starts `db.runTransaction` (`FinanceRepository.kt:704,812`) | Reads live `remainingBalancePkr` from Firestore |
| 2 | `amountPkr > liveCust.remainingBalancePkr` (`FinanceRepository.kt:708,750,821`) | Aborts transaction with clear exception; payment ledger never diverges |
| 3 | `correctPaymentEntry` recalculates paid/remaining totals and invokes `computeOverdueStatus` (`FinanceRepository.kt:890`) | **Handled Safely** (verified in 11/11 unit tests) |

#### Conclusion
**Fix Verified** - Receipt amounts, remaining balances, installment counts, and overdue amounts stay mathematically consistent.

---

### Safe Intent Handling & Role/Tab UI Integrity
#### Summary
| Field | Value |
|---|---|
| Issue Type | Uncaught Missing-Activity Exceptions & Role/Tab UI State Bugs |
| Impact | Medium |
| Affected File | `SharedComponents.kt:68`, `AdminSettingsScreen.kt:94`, `AdminShell.kt:491`, `PaymentsAndReportsScreens.kt:98` |
| Test Scenario | Missing dialer/Maps/PDF app throws `ActivityNotFoundException`; non-owner opens `AdminSettingsScreen` during loading; owner clicks "Audit Logs" shortcut |

#### How It Was Fixed
Wrapped all external `startActivity` calls in `launchActivitySafely`, changed `AdminSettingsScreen` loading fallback role to `"STAFF"`, and wired `paymentsTabRequest = "AUDIT"` from `AdminShell` into `PaymentsScreen`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Device lacks external handler and `launchActivitySafely` executes (`SharedComponents.kt:68`) | Catches `ActivityNotFoundException`, surfaces snackbar error without crashing |
| 2 | `AdminSettingsScreen` opens with `adminsState = UiState.Loading` (`AdminSettingsScreen.kt:94`) | Resolves `"STAFF"`, keeping `add_staff_admin_btn` hidden |
| 3 | Owner clicks "Audit Logs" in Admin Settings (`AdminShell.kt:491`) | Opens `PaymentsScreen` directly on the `"AUDIT"` tab (verified in 20/20 Robolectric tests) |

#### Conclusion
**Fix Verified** - All 11 JVM unit tests, 20 Robolectric integration tests, and 10 Firestore security emulator test suites passed.
