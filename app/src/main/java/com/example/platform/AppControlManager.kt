package com.example.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import java.util.Locale

data class InstalledAppItem(
    val packageName: String,
    val label: String
)

sealed interface AppActionResult {
    data class Success(val message: String, val targetLabel: String) : AppActionResult
    data class Failed(val reason: String, val targetLabel: String) : AppActionResult
}

/**
 * Play-policy-compliant Android app launcher & system action bridge.
 * Never claims success if an Activity could not be resolved or started.
 */
class AppControlManager(private val context: Context) {

    fun queryLaunchableApps(): List<InstalledAppItem> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = runCatching {
            pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        }.getOrDefault(emptyList())

        return resolved
            .filter { it.activityInfo.packageName != context.packageName }
            .map { info ->
                InstalledAppItem(
                    packageName = info.activityInfo.packageName,
                    label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                        .ifEmpty { info.activityInfo.packageName }
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    fun launchAppByPackage(packageName: String, displayLabel: String = packageName): AppActionResult {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return AppActionResult.Failed(
                reason = "No launchable entry found for $displayLabel.",
                targetLabel = displayLabel
            )
        return startIntentSafely(launchIntent, displayLabel)
    }

    fun launchAppByQuery(query: String): AppActionResult {
        val normalized = query.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) {
            return AppActionResult.Failed("App name was empty.", "App")
        }

        // First check standard system destinations
        when {
            "camera" in normalized -> return openCamera()
            "calendar" in normalized -> return openCalendar()
            "wifi" in normalized || "wi-fi" in normalized -> return openWifiSettings()
            "setting" in normalized -> return openSettings()
            "clock" in normalized || "alarm" in normalized || "timer" in normalized -> return openClockApp()
            "map" in normalized || "navigation" in normalized -> return openMaps("")
            "browser" in normalized || "chrome" in normalized || "web" in normalized -> return openBrowser("https://www.google.com")
            "phone" in normalized || "dial" in normalized -> return openDialer("")
            "message" in normalized || "sms" in normalized || "text" in normalized -> return composeSms("", "")
            "email" in normalized || "mail" in normalized || "gmail" in normalized -> return composeEmail("", "", "")
        }

        val apps = queryLaunchableApps()
        val exact = apps.firstOrNull { it.label.lowercase(Locale.ROOT) == normalized }
        val contains = exact ?: apps.firstOrNull {
            it.label.lowercase(Locale.ROOT).contains(normalized) ||
                it.packageName.lowercase(Locale.ROOT).contains(normalized)
        }

        return if (contains != null) {
            launchAppByPackage(contains.packageName, contains.label)
        } else {
            AppActionResult.Failed(
                reason = "Could not find an installed app matching \"$query\" visible to Jarvis.",
                targetLabel = query
            )
        }
    }

    fun openCamera(): AppActionResult {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        return startIntentSafely(intent, "Camera")
    }

    fun openCalendar(): AppActionResult {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/"))
        return startIntentSafely(intent, "Calendar")
    }

    fun openClockApp(): AppActionResult {
        val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS)
        return startIntentSafely(intent, "Clock & Alarms")
    }

    fun setAlarm(hour: Int, minute: Int, label: String): AppActionResult {
        val validHour = hour.coerceIn(0, 23)
        val validMinute = minute.coerceIn(0, 59)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, validHour)
            putExtra(AlarmClock.EXTRA_MINUTES, validMinute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Jarvis Alarm" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        val formatted = String.format(Locale.getDefault(), "%02d:%02d", validHour, validMinute)
        return startIntentSafely(intent, "Alarm ($formatted)")
    }

    fun openMaps(query: String): AppActionResult {
        val uri = if (query.isBlank()) {
            Uri.parse("geo:0,0?q=")
        } else {
            Uri.parse("geo:0,0?q=${Uri.encode(query)}")
        }
        return startIntentSafely(Intent(Intent.ACTION_VIEW, uri), "Maps")
    }

    fun openBrowser(url: String): AppActionResult {
        val safeUrl = if (url.startsWith("https://") || url.startsWith("http://")) {
            url
        } else {
            "https://www.google.com/search?q=${Uri.encode(url)}"
        }
        return startIntentSafely(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)), "Web Browser")
    }

    fun openDialer(phoneNumber: String): AppActionResult {
        val sanitized = phoneNumber.filter { it.isDigit() || it == '+' }
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$sanitized"))
        return startIntentSafely(intent, "Phone Dialer")
    }

    fun composeSms(recipient: String, body: String): AppActionResult {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(recipient)}")).apply {
            if (body.isNotBlank()) putExtra("sms_body", body)
        }
        return startIntentSafely(intent, "Messages")
    }

    fun composeEmail(recipient: String, subject: String, body: String): AppActionResult {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(recipient)}")).apply {
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
        }
        return startIntentSafely(intent, "Email Client")
    }

    fun queryEmailApps(): List<InstalledAppItem> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        val resolved = runCatching {
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        }.getOrDefault(emptyList())
        return resolved.map { info ->
            InstalledAppItem(
                packageName = info.activityInfo.packageName,
                label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                    .ifEmpty { info.activityInfo.packageName }
            )
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    /**
     * Drafts an email targeting a specific installed email app (e.g. "Gmail", "Outlook")
     * when requested. Reports honestly if that exact client isn't installed.
     */
    fun composeEmailViaApp(
        recipient: String,
        subject: String,
        body: String,
        preferredAppName: String
    ): AppActionResult {
        val trimmedPref = preferredAppName.trim()
        if (trimmedPref.isBlank()) {
            return composeEmail(recipient, subject, body)
        }
        val mailApps = queryEmailApps()
        val match = mailApps.firstOrNull {
            it.label.contains(trimmedPref, ignoreCase = true) ||
                it.packageName.contains(trimmedPref, ignoreCase = true)
        }
        if (match == null) {
            return AppActionResult.Failed(
                reason = "Email app \"$trimmedPref\" was not found on this device. Install it or choose another mail client.",
                targetLabel = trimmedPref
            )
        }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(recipient)}")).apply {
            setPackage(match.packageName)
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
        }
        return startIntentSafely(intent, match.label)
    }

    /**
     * Play-policy-compliant app download launcher.
     * Opens official Google Play Store listing or search page instead of sideloading APKs.
     */
    fun openPlayStoreForApp(appQuery: String): AppActionResult {
        val cleaned = appQuery.trim()
        if (cleaned.isEmpty()) {
            return AppActionResult.Failed("Specify an app name to search on Google Play.", "Play Store")
        }
        val isPackageId = Regex("^[a-zA-Z0-9_]+(\\.[a-zA-Z0-9_]+)+$").matches(cleaned)
        val marketUri = if (isPackageId) {
            Uri.parse("market://details?id=${Uri.encode(cleaned)}")
        } else {
            Uri.parse("market://search?q=${Uri.encode(cleaned)}&c=apps")
        }
        val webUri = if (isPackageId) {
            Uri.parse("https://play.google.com/store/apps/details?id=${Uri.encode(cleaned)}")
        } else {
            Uri.parse("https://play.google.com/store/search?q=${Uri.encode(cleaned)}&c=apps")
        }

        val marketIntent = Intent(Intent.ACTION_VIEW, marketUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (marketIntent.resolveActivity(context.packageManager) != null) {
            return startIntentSafely(marketIntent, "Play Store ($cleaned)")
        }
        return startIntentSafely(Intent(Intent.ACTION_VIEW, webUri), "Google Play Web ($cleaned)")
    }

    fun openSettings(): AppActionResult {
        return startIntentSafely(Intent(Settings.ACTION_SETTINGS), "System Settings")
    }

    fun openWifiSettings(): AppActionResult {
        return startIntentSafely(Intent(Settings.ACTION_WIFI_SETTINGS), "Wi-Fi Settings")
    }

    fun canHandleActionKey(actionKey: String): Boolean {
        val intent = when (actionKey) {
            "SET_ALARM" -> Intent(AlarmClock.ACTION_SET_ALARM)
            "OPEN_CALENDAR" -> Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/"))
            "OPEN_MAPS" -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=coffee"))
            "OPEN_CAMERA" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            "OPEN_BROWSER" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
            "DIAL_PHONE" -> Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))
            "SEND_SMS" -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
            "SEND_EMAIL" -> Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
            "OPEN_SETTINGS" -> Intent(Settings.ACTION_SETTINGS)
            else -> return false
        }
        return intent.resolveActivity(context.packageManager) != null
    }

    private fun startIntentSafely(intent: Intent, targetLabel: String): AppActionResult {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val canResolve = intent.resolveActivity(context.packageManager) != null
        if (!canResolve) {
            return AppActionResult.Failed(
                reason = "No compatible Android app installed to handle $targetLabel.",
                targetLabel = targetLabel
            )
        }
        return try {
            context.startActivity(intent)
            AppActionResult.Success(
                message = "Opened $targetLabel on your device.",
                targetLabel = targetLabel
            )
        } catch (e: ActivityNotFoundException) {
            AppActionResult.Failed(
                reason = "$targetLabel activity was not found on this device.",
                targetLabel = targetLabel
            )
        } catch (e: SecurityException) {
            AppActionResult.Failed(
                reason = "Android blocked access to $targetLabel due to missing permissions.",
                targetLabel = targetLabel
            )
        } catch (e: Exception) {
            AppActionResult.Failed(
                reason = "Failed to open $targetLabel: ${e.localizedMessage ?: "unknown error"}.",
                targetLabel = targetLabel
            )
        }
    }
}
