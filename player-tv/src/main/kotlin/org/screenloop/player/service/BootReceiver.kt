package org.screenloop.player.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.screenloop.player.ScreenLoopApp
import org.screenloop.player.ui.MainActivity

/**
 * Launches ScreenLoop TV automatically when the Android TV device boots or updates.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            (context.applicationContext as? ScreenLoopApp)?.logger?.info(
                "Boot",
                "Received $action, starting SignageService and MainActivity",
            )
            SignageService.start(context)
            val activityIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            runCatching { context.startActivity(activityIntent) }
        }
    }
}
