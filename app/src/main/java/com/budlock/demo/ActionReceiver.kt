package com.budlock.demo

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Handles the Enter code notification button. (Find buds opens the picker screen instead.) */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val svc = ListenerService.instance ?: return
        if (intent.action == ListenerService.ACT_CODE) {
            val typed = RemoteInput.getResultsFromIntent(intent)
                ?.getCharSequence("code")?.toString()?.trim()
            svc.onCode(typed)
        }
    }
}
