package com.budlock.demo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

object Perms {
    fun needed(): List<String> {
        val list = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            list.add(Manifest.permission.BLUETOOTH_CONNECT)
            list.add(Manifest.permission.BLUETOOTH_SCAN)
            list.add(Manifest.permission.BLUETOOTH_ADVERTISE)
        } else {
            list.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
        return list
    }

    fun has(ctx: Context): Boolean =
        needed().all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
}
