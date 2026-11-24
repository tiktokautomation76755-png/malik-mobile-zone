package com.example.dca

import com.example.data.model.CompatibilityTier
import com.example.data.model.EnrollmentMethod
import java.util.Locale

data class CompatibilityAssessment(
    val brand: String,
    val model: String,
    val androidVersion: Int,
    val tier: CompatibilityTier,
    val recommendedMethod: EnrollmentMethod,
    val summary: String,
    val capabilities: List<String>,
    val limitations: List<String>,
    val externalRequirements: List<String>
)

object DeviceCompatibilityChecker {
    val supportedBrands = listOf(
        "Samsung",
        "Xiaomi",
        "Redmi",
        "POCO",
        "OPPO",
        "Vivo",
        "Realme",
        "Infinix",
        "Tecno",
        "Motorola",
        "Google Pixel",
        "Other Android"
    )

    fun evaluate(
        brand: String,
        model: String,
        androidApiOrVersion: Int,
        hasGms: Boolean = true,
        isBootloaderLocked: Boolean = true
    ): CompatibilityAssessment {
        val normalizedBrand = brand.trim().lowercase(Locale.ROOT)
        // Accept either Android OS version (e.g. 8..16) or API level (26..36)
        val effectiveAndroidVersion = when {
            androidApiOrVersion >= 26 -> when (androidApiOrVersion) {
                26, 27 -> 8
                28 -> 9
                29 -> 10
                30 -> 11
                31, 32 -> 12
                33 -> 13
                34 -> 14
                35 -> 15
                else -> 16
            }
            else -> androidApiOrVersion
        }

        if (!hasGms || !isBootloaderLocked || effectiveAndroidVersion < 8) {
            return CompatibilityAssessment(
                brand = brand,
                model = model,
                androidVersion = effectiveAndroidVersion,
                tier = CompatibilityTier.NOT_SUPPORTED,
                recommendedMethod = EnrollmentMethod.UNSUPPORTED,
                summary = "Not supported for reliable Android Enterprise or commercial DCA management.",
                capabilities = emptyList(),
                limitations = listOf(
                    if (effectiveAndroidVersion < 8) "Android $effectiveAndroidVersion lacks modern Android Enterprise QR & Device Owner APIs (requires Android 8.0+ / recommended Android 10+)." else "Requires locked bootloader and Google Mobile Services (GMS).",
                    "Uninstall protection and persistent re-enrollment cannot be enforced reliably."
                ),
                externalRequirements = listOf(
                    "Do not finance devices with unlocked bootloaders, custom ROMs, or non-GMS China-variant firmware."
                )
            )
        }

        return when {
            normalizedBrand.contains("samsung") -> CompatibilityAssessment(
                brand = brand,
                model = model,
                androidVersion = effectiveAndroidVersion,
                tier = CompatibilityTier.FULLY_SUPPORTED,
                recommendedMethod = EnrollmentMethod.KNOX_GUARD,
                summary = "Fully supported via Samsung Knox Guard (hardware-backed) and Android Enterprise QR Device Owner.",
                capabilities = listOf(
                    "Hardware-level Knox Guard lock & custom payment reminder lockscreen",
                    "Factory-reset persistence via Knox Mobile Enrollment (KME)",
                    "Supported uninstall block & clean remote relinquish/release"
                ),
                limitations = listOf(
                    "Hardware anti-reset lock requires commercial Knox Guard licenses (~$4-$6/device) uploaded by an authorized Samsung reseller.",
                    "Free Android Enterprise QR mode works without Knox licensing after factory reset, but can be reset via Recovery/Odin without KME."
                ),
                externalRequirements = listOf(
                    "Samsung Knox Partner Portal approval + authorized Pakistan reseller IMEI upload for Knox Guard/KME.",
                    "Or factory-reset 6-tap QR provisioning for free Android Enterprise Device Owner mode."
                )
            )

            normalizedBrand.contains("motorola") || normalizedBrand.contains("pixel") || normalizedBrand.contains("google") || normalizedBrand.contains("nokia") -> CompatibilityAssessment(
                brand = brand,
                model = model,
                androidVersion = effectiveAndroidVersion,
                tier = CompatibilityTier.FULLY_SUPPORTED,
                recommendedMethod = if (effectiveAndroidVersion >= 9) EnrollmentMethod.ZERO_TOUCH else EnrollmentMethod.ANDROID_ENTERPRISE_QR,
                summary = "Fully supported clean AOSP/GMS Android Enterprise Device Owner & Google Zero-Touch.",
                capabilities = listOf(
                    "Full Android Enterprise Device Owner support (setUninstallBlocked, lockNow, DISALLOW_SAFE_BOOT)",
                    "Supports Google Zero-Touch automatic re-enrollment after factory reset (Android 9+)",
                    "Clean clearDeviceOwnerApp() release after final installment"
                ),
                limitations = listOf(
                    "Automatic re-enrollment after factory reset requires purchasing devices through an authorized Google Zero-Touch Reseller."
                ),
                externalRequirements = listOf(
                    "Google Zero-Touch Reseller registration for automatic post-reset re-enrollment, OR factory-reset QR provisioning at shop handover."
                )
            )

            normalizedBrand in listOf("xiaomi", "redmi", "poco") -> CompatibilityAssessment(
                brand = brand,
                model = model,
                androidVersion = effectiveAndroidVersion,
                tier = CompatibilityTier.PARTIALLY_SUPPORTED,
                recommendedMethod = EnrollmentMethod.ANDROID_ENTERPRISE_QR,
                summary = "Partially supported on Global GMS MIUI/HyperOS via Android Enterprise QR or Trustonic/NuovoPay OEM integration.",
                capabilities = listOf(
                    "Android Enterprise Device Owner QR setup works on factory-reset Global ROM devices",
                    "Supports lockNow(), uninstall blocking while provisioned, and clean release"
                ),
                limitations = listOf(
                    "MIUI/HyperOS aggressive battery optimization can delay background GPS sync unless battery unrestricted is enabled during setup.",
                    "Without Zero-Touch or Trustonic OEM integration, factory reset from hardware recovery clears local Device Owner."
                ),
                externalRequirements = listOf(
                    "Disable MIUI Optimization warnings only via documented DPC setup; use Google Zero-Touch Reseller or Trustonic TTP for hardware persistence."
                )
            )

            normalizedBrand in listOf("oppo", "realme", "vivo", "iqoo") -> CompatibilityAssessment(
                brand = brand,
                model = model,
                androidVersion = effectiveAndroidVersion,
                tier = CompatibilityTier.PARTIALLY_SUPPORTED,
                recommendedMethod = EnrollmentMethod.OEM_DPC,
                summary = "Partially supported on ColorOS/FuntouchOS. Standard QR Device Owner works on newer builds; hardware lock requires Trustonic/NuovoPay.",
                capabilities = listOf(
                    "Supports Android Enterprise Device Owner provisioning on Android 10+ Global units",
                    "Remote screen lock, uninstall restriction, and scheduled GPS updates when battery-exempted"
                ),
                limitations = listOf(
                    "Some ColorOS/FuntouchOS models restrict background location & autostart unless whitelisted by DPC.",
                    "Hardware-persistent reset protection requires OEM/Trustonic commercial partnership."
                ),
                externalRequirements = listOf(
                    "Verify Global/PTA-approved firmware; enroll via Factory-Reset QR or commercial Trustonic/NuovoPay agreement."
                )
            )

            normalizedBrand in listOf("infinix", "tecno", "itel") -> CompatibilityAssessment(
                brand = brand,
                model = model,
                androidVersion = effectiveAndroidVersion,
                tier = CompatibilityTier.PARTIALLY_SUPPORTED,
                recommendedMethod = EnrollmentMethod.ANDROID_ENTERPRISE_QR,
                summary = "Partially supported (widely used in Pakistan financing). Works with Android Enterprise QR; hardware anti-reset requires Transsion/Trustonic/NuovoPay.",
                capabilities = listOf(
                    "Standard Android Enterprise QR Device Owner works reliably on Infinix/Tecno Android 10+ GMS",
                    "Supports remote lock, uninstall block, and clean release after final payment"
                ),
                limitations = listOf(
                    "Standard QR Device Owner does not survive physical SP Flash Tool / recovery wipes without Transsion OEM Trustonic/NuovoPay integration."
                ),
                externalRequirements = listOf(
                    "Recommended: Pair with NuovoPay or Trustonic commercial license for high-value units; use Factory-Reset QR for standard financing."
                )
            )

            else -> CompatibilityAssessment(
                brand = brand,
                model = model,
                androidVersion = effectiveAndroidVersion,
                tier = CompatibilityTier.PARTIALLY_SUPPORTED,
                recommendedMethod = EnrollmentMethod.ANDROID_ENTERPRISE_QR,
                summary = "Partially supported via standard Android Enterprise QR provisioning (Android $effectiveAndroidVersion GMS).",
                capabilities = listOf(
                    "Standard DevicePolicyManager lock & uninstall block when provisioned as Device Owner"
                ),
                limitations = listOf(
                    "Hardware-level OEM lock persistence unverified for this brand; test 6-tap QR setup on sample unit before handover."
                ),
                externalRequirements = listOf(
                    "Requires factory reset before customer handover and Google Play Services."
                )
            )
        }
    }
}
