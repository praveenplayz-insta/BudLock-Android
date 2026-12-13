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
import android.widget.Toast

/**
 * Small foreground service. With the Bluetooth helper switched on, this service exists only
 * while Bluetooth is on: the helper starts it when Bluetooth turns on, and it stops itself
 * when Bluetooth turns off. Without the helper it stays and waits (Android gives apps no
 * other way to hear that Bluetooth turned on).
 */
class ListenerService : Service() {

    companion object {
        @Volatile
        var instance: ListenerService? = null
        const val CHANNEL = "budlock"
        const val NOTE_ID = 1
        const val ACT_CODE = "com.budlock.demo.CODE"

        /** How long Android's Allow / Deny question may stay open before we give up. */
        const val ALLOW_WAIT_SECONDS = 20

        /** Pause between method 1 being refused and method 2 starting. */
        const val GAP_MS = 6_000L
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
                BluetoothAdapter.STATE_TURNING_OFF -> haltEngine()
                BluetoothAdapter.STATE_OFF -> {
                    haltEngine()
                    onBluetoothOff()
                }
            }
        }
    }

    private fun btOn(): Boolean =
        getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true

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
        if (btOn()) {
            startEngine()
        } else {
            post("Bluetooth is off. Waiting.")
            onBluetoothOff()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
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

    private fun haltEngine() {
        engine?.stop()
        engine = null
    }

    /** Bluetooth is fully off. With the helper on, this service is not needed until it turns on. */
    private fun onBluetoothOff() {
        val helperOn = BtOffService.instance != null
        if (releasing) {
            post("Buds released. Bluetooth is off. Switch it on again when you want it back.")
            releasing = false
            if (helperOn) handler.postDelayed({ if (!btOn()) stopSelf() }, 60_000)
        } else if (helperOn) {
            stopSelf()
        } else {
            post("Bluetooth is off. Waiting.")
        }
    }

    /** Runs on the phone that holds the buds, after the other phone typed the right code. */
    private fun onCodeAccepted() {
        post("Code accepted. In 4 seconds Android will ask to turn Bluetooth off. Tap Allow to hand the buds to the other phone.")
        handler.postDelayed({ releaseBuds() }, 4000)
    }

    /**
     * Two separate methods, never at the same time.
     * Method 1 (direct): ask Android to turn Bluetooth off. Android may show its own Allow / Deny
     *   question. We wait for the answer. If you tap Deny or ignore it, nothing else happens.
     * Method 2 (backup, screen tapping): used only if Android refuses method 1 outright, and only
     *   after a pause.
     * Method 1 works only because this app is built for Android 12 (target 31).
     */
    @Suppress("DEPRECATION")
    private fun releaseBuds() {
        releasing = true
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        val started = try {
            adapter != null && adapter.disable()
        } catch (e: SecurityException) {
            false
        }
        if (!started) {
            post("Android refused the direct way. Starting the backup (screen tapping) in 6 seconds. Keep this phone unlocked.")
            handler.postDelayed({ touchRelease() }, GAP_MS)
            return
        }
        post("Android may now ask to turn Bluetooth off. Tap Allow to hand the buds to the other phone, or Deny to keep them.")
        Toast.makeText(this, "BudLock: tap Allow to hand the buds to the other phone.", Toast.LENGTH_LONG).show()
        waitForOff(ALLOW_WAIT_SECONDS)
    }

    private fun waitForOff(secondsLeft: Int) {
        if (!btOn()) return // Bluetooth is turning off; the state receiver takes it from here
        if (secondsLeft <= 0) {
            releasing = false
            post("Bluetooth stayed on, so the buds were not handed over. Nothing else was tried.")
            return
        }
        handler.postDelayed({ waitForOff(secondsLeft - 1) }, 1000)
    }

    private fun touchRelease() {
        val helper = BtOffService.instance
        if (helper == null) {
            releasing = false
            post("Turn Bluetooth off yourself to hand over the buds. (Android refused the direct way and the BudLock Bluetooth helper is not switched on.)")
            return
        }
        helper.turnBluetoothOff { ok ->
            if (!ok) {
                releasing = false
                post("Could not turn Bluetooth off automatically. Turn it off yourself to release the buds.")
            }
        }
    }

    // ---------- used by the Find buds picker screen ----------

    fun startSearch(onList: (List<FoundBuds>) -> Unit, onDone: () -> Unit) {
        val e = engine
        if (e == null) {
            post("Bluetooth is off. Turn it on first.")
            onDone()
            return
        }
        e.onFound = onList
        e.onSearchDone = onDone
        e.search()
    }

    fun clearSearchListeners() {
        engine?.onFound = null
        engine?.onSearchDone = null
    }

    fun connectTo(address: String) {
        engine?.connectTo(address)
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
        val findPi = PendingIntent.getActivity(
            this, 1,
            Intent(this, PickBudsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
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
