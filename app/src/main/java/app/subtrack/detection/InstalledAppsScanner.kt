package app.subtrack.detection

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import app.subtrack.appContainer
import app.subtrack.domain.catalog.ServiceCatalog
import app.subtrack.domain.model.DetectedCharge
import app.subtrack.domain.model.DetectionKind

/** Suggests subscriptions for catalog services whose Android app is installed on the device. */
object InstalledAppsScanner {

    /** @return number of newly inserted suggestions. Call off the main thread. */
    suspend fun scan(context: Context): Int {
        val container = context.applicationContext.appContainer
        val owned = container.subscriptionRepository.getAll().mapNotNull { it.serviceKey }.toSet()
        val pm = context.packageManager

        var added = 0
        for (service in ServiceCatalog.all) {
            if (service.key in owned) continue
            val installedPackage = service.packageNames.firstOrNull { isInstalled(pm, it) } ?: continue
            val id = container.detectedChargeRepository.add(
                DetectedCharge(
                    merchant = service.name,
                    serviceKey = service.key,
                    amount = service.defaultPrice,
                    currency = service.defaultCurrency,
                    sourceApp = installedPackage,
                    kind = DetectionKind.INSTALLED_APP,
                ),
            )
            if (id != null) added++
        }
        return added
    }

    private fun isInstalled(pm: PackageManager, packageName: String): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, 0)
        }
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }
}
