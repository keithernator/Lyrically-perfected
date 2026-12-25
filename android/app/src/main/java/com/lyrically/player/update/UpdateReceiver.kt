package com.lyrically.player.update

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lyrically.player.data.Updater

/**
 * Handles the "update now or later" notification buttons, the finished update
 * download (which installs automatically) and the installer's status callback.
 */
class UpdateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Updater.ACTION_UPDATE_NOW -> {
                // Keep the notification unless the download actually started
                // (it stays as the reminder when the install permission is
                // still missing — Updater explains with a toast).
                if (Updater.startDownload(context)) {
                    Updater.clearNotification(context)
                }
            }

            Updater.ACTION_LATER -> Updater.onLater(context)

            DownloadManager.ACTION_DOWNLOAD_COMPLETE -> {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (id > 0 && id == Updater.pendingDownloadId(context)) {
                    Updater.installDownloaded(context)
                }
            }

            Updater.ACTION_INSTALL_STATUS -> Updater.onInstallStatus(context, intent)
        }
    }
}
