package com.budlock.demo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

object Perms {
    /**
     * The notification permission is not listed: this app is built for Android 12, so Android 13+
     * asks for it by itself the first time BudLock shows its notification.
     */
    fun needed(): List<String> {
        val list = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            list.add(Manifest.permission.BLUETOOTH_CONNECT)
            list.add(Manifest.permission.BLUETOOTH_SCAN)
            list.add(Manifest.permission.BLUETOOTH_ADVERTISE)
        } else {
            list.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return list
    }

    fun has(ctx: Context): Boolean =
        needed().all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
}
