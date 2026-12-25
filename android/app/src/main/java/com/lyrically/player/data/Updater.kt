package com.lyrically.player.data

import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.lyrically.player.LyricallyApp
import com.lyrically.player.update.UpdateReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * In-app updates. The app checks this project's GitHub releases for a newer
 * version; when one exists it posts an "update now or later" notification.
 *
 * "Update now" downloads the APK with the system DownloadManager (visible
 * progress, survives the app closing) and then hands it to the system
 * package installer automatically. Android always shows its own final
 * "Install update?" confirmation — that single tap is required by the
 * platform for every sideloaded app — but nothing else is needed.
 *
 * "Later" snoozes the notification for 24 hours. Checks run on app launch,
 * every ~6 hours in the background (WorkManager) and from Settings → App
 * updates → Check now. Everything can be switched off in Settings.
 */
object Updater {

    const val RELEASES_API =
        "https://api.github.com/repos/keithernator/Lyrically-perfected/releases/latest"

    const val CHANNEL_ID = "app_updates"
    const val NOTIF_ID = 4107

    const val ACTION_UPDATE_NOW = "com.lyrically.player.ACTION_UPDATE_NOW"
    const val ACTION_LATER = "com.lyrically.player.ACTION_LATER"
    const val ACTION_INSTALL_STATUS = "com.lyrically.player.ACTION_INSTALL_STATUS"

    private const val PREFS_URL = "update_pending_url"
    private const val PREFS_VERSION = "update_pending_version"
    private const val PREFS_DOWNLOAD_ID = "update_download_id"
    private const val PREFS_SNOOZE_UNTIL = "update_snooze_until"

    /** A newer release found on GitHub. */
    data class UpdateInfo(
        val version: String,
        val notes: String,
        val apkUrl: String,
        val sizeBytes: Long,
    )

    /* --------------------------------------------------------- versions */

    /** The installed app's versionName (e.g. "0.19.0"). */
    fun currentVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    }.getOrDefault("")

    /** "0.19.0" vs "0.18.0" → true. Tags may carry a leading "v". */
    internal fun isNewer(remote: String, local: String): Boolean {
        fun parts(v: String): List<Int> =
            v.trim().removePrefix("v").split(".", "-").mapNotNull { it.toIntOrNull() }
        val r = parts(remote)
        val l = parts(local)
        if (r.isEmpty()) return false
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /** Parse GitHub's "latest release" JSON into an [UpdateInfo] (null when unusable). */
    internal fun parseRelease(json: String): UpdateInfo? = runCatching {
        val o = JSONObject(json)
        val tag = o.optString("tag_name", "")
        var apkUrl = ""
        var size = 0L
        val assets = o.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                if (a.optString("name", "").endsWith(".apk")) {
                    apkUrl = a.optString("browser_download_url", "")
                    size = a.optLong("size", 0L)
                    break
                }
            }
        }
        if (tag.isBlank() || apkUrl.isBlank()) null
        else UpdateInfo(tag.removePrefix("v"), o.optString("body", ""), apkUrl, size)
    }.getOrNull()

    /** Ask GitHub for the newest release. Returns info only when it is newer than us. */
    suspend fun check(context: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL(RELEASES_API).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 15_000
                conn.readTimeout = 20_000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "Lyrically/" + currentVersion(context))
                if (conn.responseCode !in 200..299) {
                    null
                } else {
                    val text = conn.inputStream.bufferedReader().use { it.readText() }
                    val info = parseRelease(text)
                    if (info != null && isNewer(info.version, currentVersion(context))) info else null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    /* --------------------------------------------------- snooze / skip */

    private fun snooze(context: Context) {
        LyricallyApp.prefs.edit()
            .putLong(PREFS_SNOOZE_UNTIL, System.currentTimeMillis() + 24L * 60 * 60 * 1000)
            .apply()
    }

    private fun isSnoozed(context: Context): Boolean =
        System.currentTimeMillis() < LyricallyApp.prefs.getLong(PREFS_SNOOZE_UNTIL, 0L)

    fun clearSnooze(context: Context) {
        LyricallyApp.prefs.edit().remove(PREFS_SNOOZE_UNTIL).apply()
    }

    /* ------------------------------------------------- notify + flow */

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "App updates",
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply { description = "New Lyrically versions — update now or later" }
                )
            }
        }
    }

    /** Post the "update now or later" notification for [info]. */
    fun notifyUpdate(context: Context, info: UpdateInfo) {
        ensureChannel(context)
        LyricallyApp.prefs.edit()
            .putString(PREFS_VERSION, info.version)
            .putString(PREFS_URL, info.apkUrl)
            .apply()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.areNotificationsEnabled()) return
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        fun actionIntent(action: String, code: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context, code,
                Intent(context, UpdateReceiver::class.java).setAction(action),
                flags,
            )
        val sizeMb = if (info.sizeBytes > 0) " (" + (info.sizeBytes / (1024 * 1024)) + " MB)" else ""
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Lyrically v" + info.version + " is available")
            .setContentText("Update now or later — it downloads and installs by itself")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "A new version is ready" + sizeMb + ". Tap Update now and Lyrically downloads " +
                        "and installs it automatically — you only confirm once.",
                )
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .addAction(0, "Update now", actionIntent(ACTION_UPDATE_NOW, 1))
            .addAction(0, "Later", actionIntent(ACTION_LATER, 2))
            .build()
        runCatching { nm.notify(NOTIF_ID, notification) }
    }

    fun clearNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.cancel(NOTIF_ID) }
    }

    /** "Later": hide the notification and stay quiet for a day. */
    fun onLater(context: Context) {
        snooze(context)
        clearNotification(context)
    }

    /** The download id we are waiting on (-1 when none). */
    fun pendingDownloadId(context: Context): Long =
        LyricallyApp.prefs.getLong(PREFS_DOWNLOAD_ID, -1L)

    /**
     * "Update now": start the APK download with the system DownloadManager.
     * Returns false (and explains) when the install permission is missing —
     * the notification stays so the user can tap again after granting it.
     */
    fun startDownload(context: Context): Boolean {
        val url = LyricallyApp.prefs.getString(PREFS_URL, "") ?: ""
        val version = LyricallyApp.prefs.getString(PREFS_VERSION, "") ?: ""
        if (url.isBlank()) {
            Toast.makeText(context, "No pending update found — check Settings → App updates", Toast.LENGTH_LONG).show()
            return false
        }
        // Android 8+: the user must allow installs from Lyrically once.
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(
                context,
                "Allow Lyrically to install updates on the next screen, then tap Update now again",
                Toast.LENGTH_LONG,
            ).show()
            runCatching {
                context.startActivity(
                    Intent(
                        AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + context.packageName),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return false
        }
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        // A leftover file from an earlier attempt would make the download fail.
        runCatching {
            File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                "updates/Lyrically-update.apk",
            ).delete()
        }
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("Lyrically v$version")
            .setDescription("Downloading update — it installs automatically when done")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(
                context, Environment.DIRECTORY_DOWNLOADS, "updates/Lyrically-update.apk"
            )
            .setMimeType("application/vnd.android.package-archive")
        val id = dm.enqueue(request)
        LyricallyApp.prefs.edit().putLong(PREFS_DOWNLOAD_ID, id).apply()
        Toast.makeText(context, "Downloading v$version — it will install automatically", Toast.LENGTH_LONG).show()
        return true
    }

    /** The download finished: hand the APK to the system installer. */
    fun installDownloaded(context: Context) {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = pendingDownloadId(context)
        if (id < 0) return
        val uri = dm.getUriForDownloadedFile(id)
        if (uri == null) {
            Toast.makeText(
                context,
                "The update download went missing — try Check now in Settings",
                Toast.LENGTH_LONG,
            ).show()
            return
        }
        try {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL
            )
            val sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                context.contentResolver.openInputStream(uri).use { input ->
                    requireNotNull(input) { "downloaded apk unreadable" }
                    session.openWrite("lyrically", 0, -1).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                // Mutable on Android 12+ so the system can fill in the status extras.
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val status = PendingIntent.getBroadcast(
                    context, 3,
                    Intent(context, UpdateReceiver::class.java).setAction(ACTION_INSTALL_STATUS),
                    flags,
                )
                session.commit(status.intentSender)
            }
        } catch (e: Exception) {
            // Fallback: plain install view — still just one confirmation tap.
            val opened = runCatching {
                val view = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(view)
            }.isSuccess
            if (!opened) {
                Toast.makeText(
                    context,
                    "Update downloaded — install it from Lyrically's Downloads folder",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    /** Status callback from the installer session. */
    fun onInstallStatus(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, Int.MIN_VALUE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // The system's own "Do you want to install this update?" dialog.
                val confirm: Intent? = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    legacyConfirmIntent(intent)
                }
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirm) }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                LyricallyApp.prefs.edit().remove(PREFS_DOWNLOAD_ID).apply()
                Toast.makeText(context, "Updated to the latest version ✓", Toast.LENGTH_LONG).show()
            }
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
                Toast.makeText(
                    context,
                    "Update install failed" + (if (msg.isNotBlank()) " ($msg)" else "") +
                        " — the APK is saved in Lyrically's Downloads folder",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun legacyConfirmIntent(intent: Intent): Intent? =
        intent.getParcelableExtra(Intent.EXTRA_INTENT)

    /* --------------------------------------------- background checks */

    /**
     * Quiet check used by the launch hook and the periodic worker: honors the
     * Settings toggle and the "Later" snooze, then notifies when warranted.
     */
    suspend fun autoCheck(context: Context) {
        if (!Settings.autoUpdateCheck(context)) return
        if (isSnoozed(context)) return
        val info = check(context) ?: return
        notifyUpdate(context, info)
    }

    /** Schedule the every-~6-hours background check (WorkManager). */
    fun schedule(context: Context) {
        runCatching {
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "lyrically-update-check",
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
