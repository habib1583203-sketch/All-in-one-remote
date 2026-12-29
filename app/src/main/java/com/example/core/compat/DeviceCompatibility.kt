package com.example.core.compat

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Immutable

/**
 * Visual/animation scaling tier selected automatically from device RAM and
 * low-RAM flags so the app stays responsive on 2GB+ entry devices while
 * keeping smooth polish on flagship hardware.
 */
enum class PerformanceTier(val label: String) {
    REDUCED("Lightweight (Low-RAM)"),
    BALANCED("Balanced"),
    HIGH("Full Motion"),
}

/** Normalized global OEM / Android device brand families. */
enum class OemBucket(val displayName: String) {
    SAMSUNG("Samsung"),
    TECNO("TECNO"),
    INFINIX("Infinix"),
    ITEL("itel"),
    VIVO("Vivo"),
    OPPO("OPPO"),
    ONEPLUS("OnePlus"),
    XIAOMI("Xiaomi"),
    REDMI("Redmi"),
    POCO("POCO"),
    HUAWEI("Huawei"),
    NOKIA("Nokia"),
    REALME("Realme"),
    MOTOROLA("Motorola"),
    GOOGLE_PIXEL("Google Pixel"),
    SONY("Sony"),
    ASUS("ASUS"),
    OTHER("Other Android"),
}

@Immutable
data class DeviceCompatibilitySnapshot(
    val apiLevel: Int,
    val androidVersionRelease: String,
    val supportsTargetBaselineApi26: Boolean,
    val oemBucket: OemBucket,
    val rawManufacturer: String,
    val rawBrand: String,
    val model: String,
    val totalRamMb: Long,
    val isLowRamDevice: Boolean,
    val performanceTier: PerformanceTier,
    val hasGooglePlayServices: Boolean,
    val hasWifiHardware: Boolean,
    val hasIrEmitter: Boolean,
    val hasBluetooth: Boolean,
    val hasCamera: Boolean,
    val hasMicrophone: Boolean,
    val apiFeatureFlags: List<String>,
    val compatibilityNotes: List<String>,
) {
    val shortSummary: String
        get() = "${oemBucket.displayName} $model • API $apiLevel • ${totalRamMb} MB RAM"

    val gmsStatusLabel: String
        get() = if (hasGooglePlayServices) {
            "Google Play Services available"
        } else {
            "No GMS detected (local features remain active)"
        }
}

object DeviceCompatibility {
    const val GMS_PACKAGE = "com.google.android.gms"
    const val TARGET_COMPAT_BASELINE_API = Build.VERSION_CODES.O // API 26 (Android 8.0+)
    private const val LOW_RAM_THRESHOLD_MB = 3072L
    private const val HIGH_TIER_RAM_THRESHOLD_MB = 5632L

    /**
     * Pure JVM-testable OEM normalization supporting all target global brands.
     */
    fun normalizeOemBucket(manufacturer: String?, brand: String?): OemBucket {
        val m = manufacturer.orEmpty().trim().lowercase()
        val b = brand.orEmpty().trim().lowercase()
        val combined = "$m $b"
        return when {
            b == "poco" || combined.contains("poco") -> OemBucket.POCO
            b == "redmi" || combined.contains("redmi") -> OemBucket.REDMI
            m.contains("xiaomi") || b.contains("xiaomi") || b == "mi" -> OemBucket.XIAOMI
            m.contains("samsung") || b.contains("samsung") -> OemBucket.SAMSUNG
            m.contains("tecno") || b.contains("tecno") -> OemBucket.TECNO
            m.contains("infinix") || b.contains("infinix") -> OemBucket.INFINIX
            m.contains("itel") || b.contains("itel") -> OemBucket.ITEL
            m.contains("oneplus") || b.contains("oneplus") -> OemBucket.ONEPLUS
            m.contains("realme") || b.contains("realme") -> OemBucket.REALME
            m.contains("oppo") || b.contains("oppo") -> OemBucket.OPPO
            m.contains("vivo") || b.contains("vivo") || b == "iqoo" -> OemBucket.VIVO
            m.contains("huawei") || b.contains("huawei") || m.contains("honor") -> OemBucket.HUAWEI
            m.contains("nokia") || b.contains("nokia") || m.contains("hmd") -> OemBucket.NOKIA
            m.contains("motorola") || b.contains("motorola") || b == "moto" -> OemBucket.MOTOROLA
            m.contains("google") || b.contains("google") || b.contains("pixel") -> OemBucket.GOOGLE_PIXEL
            m.contains("sony") || b.contains("sony") -> OemBucket.SONY
            m.contains("asus") || b.contains("asus") -> OemBucket.ASUS
            else -> OemBucket.OTHER
        }
    }

    /**
     * Pure JVM-testable performance tier calculation for 2GB+ low-RAM up to flagship hardware.
     */
    fun resolvePerformanceTier(totalRamMb: Long, isLowRamDevice: Boolean): PerformanceTier = when {
        isLowRamDevice || (totalRamMb in 1L..LOW_RAM_THRESHOLD_MB) -> PerformanceTier.REDUCED
        totalRamMb >= HIGH_TIER_RAM_THRESHOLD_MB -> PerformanceTier.HIGH
        else -> PerformanceTier.BALANCED
    }

    /**
     * Pure JVM-testable compatibility notes generator so Huawei HMS, low-RAM,
     * and Android API-specific caveats are surfaced honestly.
     */
    fun buildCompatibilityNotes(
        apiLevel: Int,
        oemBucket: OemBucket,
        hasGooglePlayServices: Boolean,
        isLowRamDevice: Boolean,
        totalRamMb: Long,
        hasIrEmitter: Boolean,
    ): List<String> = buildList {
        if (apiLevel < TARGET_COMPAT_BASELINE_API) {
            add("Running below Android 8.0 (API 26) target baseline; some modern system APIs fall back safely.")
        }
        if (!hasGooglePlayServices) {
            add(
                if (oemBucket == OemBucket.HUAWEI) {
                    "Huawei device without Google Play Services detected; Google Sign-In and cloud sync gracefully stay unavailable while local controls remain usable."
                } else {
                    "Google Play Services not available; cloud sign-in/sync may be unavailable while local controls remain usable."
                }
            )
        }
        if (isLowRamDevice || totalRamMb in 1L..LOW_RAM_THRESHOLD_MB) {
            add("Lightweight visual mode active to reduce memory pressure and keep launch responsive on 2–3 GB RAM devices.")
        }
        if (!hasIrEmitter) {
            add("No built-in infrared (IR) blaster detected; IR-only TV commands require network or external bridge control.")
        }
        if (apiLevel >= Build.VERSION_CODES.Q) {
            add("Android 10+ MAC address privacy active; unavailable remote MAC addresses remain explicitly marked unavailable.")
        }
        if (apiLevel >= Build.VERSION_CODES.TIRAMISU) {
            add("Android 13+ notification and nearby Wi-Fi runtime permissions are enforced explicitly.")
        }
        if (oemBucket in setOf(OemBucket.TECNO, OemBucket.INFINIX, OemBucket.ITEL, OemBucket.XIAOMI, OemBucket.REDMI, OemBucket.POCO, OemBucket.OPPO, OemBucket.VIVO)) {
            add("Vendor battery optimization may pause background scanning; active scans always run cleanly while the app is open.")
        }
    }

    fun inspect(context: Context): DeviceCompatibilitySnapshot {
        val pm = context.packageManager
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val totalRamMb = try {
            am?.getMemoryInfo(memInfo)
            memInfo.totalMem / (1024L * 1024L)
        } catch (_: Throwable) {
            0L
        }
        val isLowRam = try {
            am?.isLowRamDevice == true
        } catch (_: Throwable) {
            false
        }
        val apiLevel = Build.VERSION.SDK_INT
        val rawManufacturer = Build.MANUFACTURER.orEmpty()
        val rawBrand = Build.BRAND.orEmpty()
        val model = Build.MODEL.orEmpty().ifBlank { "Android Device" }
        val oem = normalizeOemBucket(rawManufacturer, rawBrand)
        val hasGms = checkGooglePlayServices(pm)
        val hasWifi = pm.hasSystemFeature(PackageManager.FEATURE_WIFI)
        val hasIr = pm.hasSystemFeature(PackageManager.FEATURE_CONSUMER_IR)
        val hasBluetooth = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
        val hasCamera = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        val hasMic = pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
        val tier = resolvePerformanceTier(totalRamMb, isLowRam)

        val apiFlags = buildList {
            if (apiLevel >= Build.VERSION_CODES.O) add("API 26+ Notification Channels & Adaptive Icons")
            if (apiLevel >= Build.VERSION_CODES.Q) add("API 29+ Scoped Storage & Privacy Guard")
            if (apiLevel >= Build.VERSION_CODES.R) add("API 30+ Window Insets & Package Visibility")
            if (apiLevel >= Build.VERSION_CODES.S) add("API 31+ Modern Bluetooth & Splash Policy")
            if (apiLevel >= Build.VERSION_CODES.TIRAMISU) add("API 33+ Nearby Wi-Fi Devices & Notifications")
            if (apiLevel >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) add("API 34+ Foreground Service Type Guard")
        }

        val notes = buildCompatibilityNotes(
            apiLevel = apiLevel,
            oemBucket = oem,
            hasGooglePlayServices = hasGms,
            isLowRamDevice = isLowRam,
            totalRamMb = totalRamMb,
            hasIrEmitter = hasIr,
        )

        return DeviceCompatibilitySnapshot(
            apiLevel = apiLevel,
            androidVersionRelease = Build.VERSION.RELEASE.orEmpty().ifBlank { "Unknown" },
            supportsTargetBaselineApi26 = apiLevel >= TARGET_COMPAT_BASELINE_API,
            oemBucket = oem,
            rawManufacturer = rawManufacturer,
            rawBrand = rawBrand,
            model = model,
            totalRamMb = totalRamMb,
            isLowRamDevice = isLowRam,
            performanceTier = tier,
            hasGooglePlayServices = hasGms,
            hasWifiHardware = hasWifi,
            hasIrEmitter = hasIr,
            hasBluetooth = hasBluetooth,
            hasCamera = hasCamera,
            hasMicrophone = hasMic,
            apiFeatureFlags = apiFlags,
            compatibilityNotes = notes,
        )
    }

    private fun checkGooglePlayServices(pm: PackageManager): Boolean {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(GMS_PACKAGE, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(GMS_PACKAGE, 0)
            }
            info.applicationInfo?.enabled == true
        } catch (_: Throwable) {
            false
        }
    }
}
