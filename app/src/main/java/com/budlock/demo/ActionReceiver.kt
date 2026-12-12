package com.budlock.demo

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Handles the two notification buttons: Find buds, Enter code. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val svc = ListenerService.instance ?: return
        when (intent.action) {
            ListenerService.ACT_FIND -> svc.onFind()
            ListenerService.ACT_CODE -> {
                val typed = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence("code")?.toString()?.trim()
                svc.onCode(typed)
            }
        }
    }
}
