package com.budlock.demo

import android.accessibilityservice.AccessibilityService
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Optional helper. After a code is accepted it turns this phone's Bluetooth off, so the buds
 * are released and the other phone can connect. Android does not let normal apps do this.
 * First try: open Quick Settings and tap the Bluetooth tile.
 * Second try: open Bluetooth settings and tap the switch that is labelled Bluetooth.
 * It checks the real Bluetooth state afterwards, so it knows if it worked.
 */
class BtOffService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: BtOffService? = null
    }

    private val handler = Handler(Looper.getMainLooper())
    private var done: ((Boolean) -> Unit)? = null
    private var tries = 0

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    private fun btOn(): Boolean =
        getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true

    private fun finish(ok: Boolean) {
        val cb = done
        done = null
        cb?.invoke(ok)
    }

    fun turnBluetoothOff(callback: (Boolean) -> Unit) {
        done = callback
        if (!btOn()) {
            finish(true)
            return
        }
        tries = 0
        performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        handler.postDelayed({ tryTile() }, 1000)
    }

    private fun clickableOf(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var c: AccessibilityNodeInfo? = n
        while (c != null && !c.isClickable) c = c.parent
        return c
    }

    private fun tryTile() {
        var clicked = false
        val root = rootInActiveWindow
        if (root != null) {
            for (n in root.findAccessibilityNodeInfosByText("Bluetooth")) {
                val target = clickableOf(n)
                if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    clicked = true
                    break
                }
            }
        }
        if (clicked) {
            handler.postDelayed({
                performGlobalAction(GLOBAL_ACTION_BACK)
                handler.postDelayed({
                    if (!btOn()) finish(true) else fallbackSettings()
                }, 2000)
            }, 700)
        } else if (++tries < 6) {
            handler.postDelayed({ tryTile() }, 600)
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
            fallbackSettings()
        }
    }

    private fun fallbackSettings() {
        try {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            finish(false)
            return
        }
        tries = 0
        handler.postDelayed({ trySwitch() }, 1500)
    }

    private fun label(n: AccessibilityNodeInfo?): String =
        ((n?.text?.toString() ?: "") + " " + (n?.contentDescription?.toString() ?: "")).lowercase()

    /** Only accept a switch that has the word Bluetooth next to it, so no other setting is touched. */
    private fun nearBluetoothLabel(sw: AccessibilityNodeInfo): Boolean {
        var p: AccessibilityNodeInfo? = sw
        for (level in 0 until 3) {
            if (p == null) return false
            if (label(p).contains("bluetooth")) return true
            for (k in 0 until p.childCount) {
                if (label(p.getChild(k)).contains("bluetooth")) return true
            }
            p = p.parent
        }
        return false
    }

    private fun findSwitch(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (n.isCheckable && n.isChecked && nearBluetoothLabel(n)) return n
        for (i in 0 until n.childCount) {
            val child = n.getChild(i) ?: continue
            val found = findSwitch(child)
            if (found != null) return found
        }
        return null
    }

    private fun trySwitch() {
        val root = rootInActiveWindow
        val sw = if (root != null) findSwitch(root) else null
        val target = if (sw == null) null else (if (sw.isClickable) sw else clickableOf(sw))
        if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            handler.postDelayed({
                performGlobalAction(GLOBAL_ACTION_BACK)
                handler.postDelayed({ finish(!btOn()) }, 2000)
            }, 700)
        } else if (++tries < 5) {
            handler.postDelayed({ trySwitch() }, 700)
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
            finish(false)
        }
    }
}
