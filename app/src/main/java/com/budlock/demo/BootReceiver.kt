package com.budlock.demo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Starts the small listener after the phone restarts. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!Perms.has(context)) return
        try {
            context.startForegroundService(Intent(context, ListenerService::class.java))
        } catch (e: Exception) {
            // Some phones refuse; opening the app once starts it again.
        }
    }
}
