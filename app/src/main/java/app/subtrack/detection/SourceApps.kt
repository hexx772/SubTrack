package app.subtrack.detection

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony

/** An installed launchable app. */
data class InstalledApp(val packageName: String, val label: String)

/** Android side of source detection: installed apps, their labels and what kind of app they are. */
object SourceApps {

    fun label(context: Context, packageName: String): String = try {
        val pm = context.packageManager
        pm.getApplicationInfo(packageName, 0).loadLabel(pm).toString()
    } catch (e: Exception) {
        packageName
    }

    fun defaultSmsApp(context: Context): String? = try {
        Telephony.Sms.getDefaultSmsPackage(context)
    } catch (e: Exception) {
        null
    }

    /** A bank / wallet of the built-in list, or the phone's SMS app (bank SMS arrive there). */
    fun isKnownBank(context: Context, packageName: String): Boolean =
        PaymentSources.isTransactionSource(packageName) || packageName == defaultSmsApp(context)

    fun allowsBare(context: Context, packageName: String): Boolean =
        PaymentSources.allowsBare(packageName) && packageName != defaultSmsApp(context)

    /** All apps with a launcher icon, except SubTrack itself, sorted by label. Call off the main thread. */
    fun launchable(context: Context): List<InstalledApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .map { InstalledApp(it, label(context, it)) }
            .sortedBy { it.label.lowercase() }
    }

    /** May this unknown app be a bank at all? Used only before asking the user. */
    fun mayBeBank(context: Context, packageName: String): Boolean {
        if (SourcePolicy.isDenied(packageName) || PaymentSources.isWhitelisted(packageName)) return false
        val pm = context.packageManager
        return try {
            if (pm.getLaunchIntentForPackage(packageName) == null) return false
            val info = pm.getApplicationInfo(packageName, 0)
            info.category !in NON_BANK_CATEGORIES && packageName !in browsersMailAndSms(pm)
        } catch (e: Exception) {
            false
        }
    }

    private val NON_BANK_CATEGORIES = setOf(
        ApplicationInfo.CATEGORY_GAME, ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO,
        ApplicationInfo.CATEGORY_IMAGE, ApplicationInfo.CATEGORY_SOCIAL, ApplicationInfo.CATEGORY_NEWS,
        ApplicationInfo.CATEGORY_MAPS,
    )

    private fun browsersMailAndSms(pm: PackageManager): Set<String> = listOf(
        Intent(Intent.ACTION_VIEW, Uri.parse("https://example.invalid")).addCategory(Intent.CATEGORY_BROWSABLE),
        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")),
        Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
    ).flatMap { pm.queryIntentActivities(it, PackageManager.MATCH_ALL) }
        .map { it.activityInfo.packageName }
        .toSet()
}
