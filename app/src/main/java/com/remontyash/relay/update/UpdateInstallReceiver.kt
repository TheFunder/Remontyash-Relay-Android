package com.remontyash.relay.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AppUpdater.ACTION_INSTALL_RESULT) return
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val expected = AppUpdater.expectedSessionId()
        if (expected >= 0 && sessionId != expected) return

        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirm == null || !isSafeInstallerConfirmIntent(context, confirm)) {
                    AppUpdater.clearPendingSession(sessionId)
                    AppUpdater.reportFailure("Отклонён небезопасный запрос подтверждения установки")
                    return
                }
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirm) }
                    .onFailure {
                        AppUpdater.clearPendingSession(sessionId)
                        AppUpdater.reportFailure("Не удалось открыть окно установки")
                    }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                AppUpdater.clearPendingSession(sessionId)
                AppUpdater.reportDone()
            }
            else -> {
                AppUpdater.clearPendingSession(sessionId)
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                AppUpdater.reportFailure("Установка не выполнена${if (msg.isNotBlank()) ": $msg" else ""}")
            }
        }
    }

    private fun isSafeInstallerConfirmIntent(context: Context, confirm: Intent): Boolean {
        val scheme = confirm.data?.scheme
        if (scheme != null && scheme != "package") return false
        val resolved = context.packageManager.resolveActivity(confirm, 0) ?: return false
        val info = resolved.activityInfo ?: return false
        if (info.packageName == context.packageName) return false
        return (info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
    }
}
