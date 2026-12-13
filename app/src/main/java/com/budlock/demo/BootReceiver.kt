package com.budlock.demo

import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** After a restart, starts the listener only if Bluetooth is already on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!Perms.has(context)) return
        val on = context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
        if (!on) return
        try {
            context.startForegroundService(Intent(context, ListenerService::class.java))
        } catch (e: Exception) {
            // Some phones refuse; opening the app once starts it again.
        }
    }
}
