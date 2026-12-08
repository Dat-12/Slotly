package com.dtd.slotly.app

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.dtd.slotly.R

/** Tải APK bản mới qua DownloadManager rồi mở trình cài đặt. */
object Updater {

    private const val MIME_APK = "application/vnd.android.package-archive"

    fun downloadAndInstall(context: Context, apkUrl: String, tag: String) {
        if (!canInstall(context)) {
            // Chưa cấp quyền cài: mở màn hình hệ thống, người dùng bấm tải lại sau khi cấp.
            context.startActivity(installPermissionIntent(context))
            Toast.makeText(context, R.string.update_install_permission, Toast.LENGTH_LONG).show()
            return
        }
        val appContext = context.applicationContext
        val request = DownloadManager.Request(Uri.parse(apkUrl))
            .setTitle(appContext.getString(R.string.update_download_title, tag))
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setMimeType(MIME_APK)
            .setDestinationInExternalFilesDir(
                appContext, Environment.DIRECTORY_DOWNLOADS, "slotly-$tag.apk"
            )
        val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = dm.enqueue(request)

        ContextCompat.registerReceiver(
            appContext,
            object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return
                    appContext.unregisterReceiver(this)
                    openInstall(appContext, dm, id)
                }
            },
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** Mở màn hình hệ thống cho phép "cài ứng dụng không rõ nguồn gốc". */
    private fun installPermissionIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )

    private fun openInstall(context: Context, dm: DownloadManager, id: Long) {
        val ok = runCatching {
            dm.openDownloadedFile(id).use { pfd -> pfd.fileDescriptor.valid() }
        }.getOrDefault(false)
        if (!ok) {
            Toast.makeText(context, R.string.update_download_failed, Toast.LENGTH_LONG).show()
            return
        }
        val uri = dm.getUriForDownloadedFile(id)
        val install = Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setDataAndType(uri, MIME_APK)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching {
            context.startActivity(install)
        }.onFailure {
            Toast.makeText(context, R.string.update_download_failed, Toast.LENGTH_LONG).show()
        }
    }
}
