package com.budlock.demo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings

/**
 * Small foreground service. It waits quietly while Bluetooth is off and starts the
 * BudLock engine when Bluetooth turns on. Android requires its notification.
 */
class ListenerService : Service() {

    companion object {
        @Volatile
        var instance: ListenerService? = null
        const val CHANNEL = "budlock"
        const val NOTE_ID = 1
        const val ACT_FIND = "com.budlock.demo.FIND"
        const val ACT_CODE = "com.budlock.demo.CODE"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var engine: Engine? = null
    private var registered = false
    private var releasing = false
    private var lastText = "Starting..."

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                BluetoothAdapter.STATE_ON -> startEngine()
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> stopEngine()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "BudLock", NotificationManager.IMPORTANCE_LOW)
        )
        try {
            val n = buildNote(lastText)
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(NOTE_ID, n)
            }
        } catch (e: Exception) {
            stopSelf()
            return
        }
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(btReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(btReceiver, filter)
        }
        registered = true
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter != null && adapter.isEnabled) startEngine() else post("Bluetooth is off. Waiting.")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (registered) {
            unregisterReceiver(btReceiver)
            registered = false
        }
        engine?.stop()
        engine = null
        instance = null
        super.onDestroy()
    }

    private fun startEngine() {
        if (engine != null) return
        if (!Perms.has(this)) {
            post("Open BudLock once and allow all permissions.")
            return
        }
        try {
            val e = Engine(this, { text -> post(text) }, { onCodeAccepted() })
            engine = e
            e.start()
        } catch (ex: Exception) {
            engine = null
            post("Could not start: " + ex.javaClass.simpleName)
        }
    }

    private fun stopEngine() {
        engine?.stop()
        engine = null
        if (releasing) {
            post("Buds released. Bluetooth is off. Turn it on again when you want it back.")
            releasing = false
        } else {
            post("Bluetooth is off. Waiting.")
        }
    }

    /** Runs on the phone that holds the buds, after the other phone typed the right code. */
    private fun onCodeAccepted() {
        post("Code accepted. Turning Bluetooth off in 4 seconds so the buds can move to the other phone.")
        handler.postDelayed({ releaseBuds() }, 4000)
    }

    private fun releaseBuds() {
        val helper = BtOffService.instance
        if (helper == null) {
            post("Code accepted. Turn Bluetooth off yourself to release the buds. (The BudLock Bluetooth helper is not switched on.)")
            return
        }
        releasing = true
        helper.turnBluetoothOff { ok ->
            if (!ok) {
                releasing = false
                post("Could not turn Bluetooth off automatically. Turn it off yourself to release the buds.")
            }
        }
    }

    fun onFind() {
        val e = engine
        if (e == null) post("Bluetooth is off. Turn it on first.") else e.findBuds()
    }

    fun onCode(typed: String?) {
        val e = engine
        if (e == null) {
            post("Bluetooth is off. Turn it on first.")
        } else if (typed == null || !Regex("\\d{6}").matches(typed)) {
            post("Type exactly 6 digits, then tap send.")
        } else {
            e.submitCode(typed)
        }
    }

    fun post(text: String) {
        lastText = text
        getSystemService(NotificationManager::class.java).notify(NOTE_ID, buildNote(text))
    }

    private fun buildNote(text: String): Notification {
        val findPi = PendingIntent.getBroadcast(
            this, 1,
            Intent(this, ActionReceiver::class.java).setAction(ACT_FIND),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val codePi = PendingIntent.getBroadcast(
            this, 2,
            Intent(this, ActionReceiver::class.java).setAction(ACT_CODE),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val btPi = PendingIntent.getActivity(
            this, 3,
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val input = RemoteInput.Builder("code").setLabel("6-digit code").build()
        val findAction = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_menu_search), "Find buds", findPi
        ).build()
        val codeAction = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_menu_edit), "Enter code", codePi
        ).addRemoteInput(input).build()
        val btAction = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_menu_preferences), "Bluetooth", btPi
        ).build()
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("BudLock")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(findAction)
            .addAction(codeAction)
            .addAction(btAction)
            .build()
    }
}
