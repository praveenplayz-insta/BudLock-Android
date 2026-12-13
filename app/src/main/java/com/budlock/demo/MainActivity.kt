package com.budlock.demo

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** One-time setup screen: permissions, Bluetooth helper and battery settings. */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val info = TextView(this).apply {
            text = "BudLock runs in the background while Bluetooth is on.\n\n" +
                "1. Tap Allow and start, and accept every permission.\n" +
                "2. Tap Battery settings and let BudLock run without limits.\n" +
                "3. Only on the phone that holds the buds: tap Bluetooth helper and switch on BudLock Bluetooth helper. " +
                "If the switch is greyed out: Settings, Apps, BudLock, three dots, Allow restricted settings.\n\n" +
                "Then close this screen. Pull down the BudLock notification to use Find buds, Enter code and Bluetooth.\n\n" +
                "Demo: after a correct code, the phone holding the buds turns its Bluetooth off so the other phone can connect."
            textSize = 16f
            setPadding(48, 64, 48, 32)
        }
        val allow = Button(this).apply {
            text = "Allow and start"
            setOnClickListener { requestPermissions(Perms.needed().toTypedArray(), 1) }
        }
        val battery = Button(this).apply {
            text = "Battery settings"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
        val helper = Button(this).apply {
            text = "Bluetooth helper"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(info)
            addView(allow)
            addView(battery)
            addView(helper)
        })
    }

    override fun onResume() {
        super.onResume()
        if (Perms.has(this)) startListener()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (Perms.has(this)) {
            startListener()
            Toast.makeText(this, "BudLock is running. You can close this screen.", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "Please allow all permissions.", Toast.LENGTH_LONG).show()
        }
    }

    private fun startListener() {
        try {
            startForegroundService(Intent(this, ListenerService::class.java))
        } catch (e: Exception) {
            Toast.makeText(this, "Could not start BudLock.", Toast.LENGTH_LONG).show()
        }
    }
}
