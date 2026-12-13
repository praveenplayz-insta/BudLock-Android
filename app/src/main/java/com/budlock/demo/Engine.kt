package com.budlock.demo

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Every phone can act as the "buds" (GATT server that speaks a code) and as the
 * "new phone" (finds buds, asks for a code, sends the code back).
 * Calls come from the main thread except GATT callbacks, which hop to the handler.
 */
@SuppressLint("MissingPermission")
class Engine(
    private val ctx: Context,
    private val status: (String) -> Unit,
    private val onAccepted: () -> Unit,
) {

    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("b0d10c4b-6c0c-4b5e-9a3a-5d2f6b1d0001")
        val CHAR_UUID: UUID = UUID.fromString("b0d10c4b-6c0c-4b5e-9a3a-5d2f6b1d0002")
        private const val SCAN_TIMEOUT_MS = 10_000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val rng = SecureRandom()
    private val results = ConcurrentHashMap<String, String>()

    private var adapter: BluetoothAdapter? = null
    private var server: BluetoothGattServer? = null
    private var tts: TextToSpeech? = null

    @Volatile private var ttsReady = false
    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var lastSent = ' '
    private var scanning = false

    private val core = BudLockCore(
        random32 = { rng.nextInt().toLong() and 0xFFFFFFFFL },
        speakCode = { code -> speak(code) },
        switchTo = { _ -> handler.post { onAccepted() }; true },
    )

    private fun say(text: String) {
        handler.post { status(text) }
    }

    // ---------- buds side ----------

    fun start() {
        val mgr = ctx.getSystemService(BluetoothManager::class.java) ?: return
        adapter = mgr.adapter
        tts = TextToSpeech(ctx) { s -> ttsReady = (s == TextToSpeech.SUCCESS) }
        val srv = mgr.openGattServer(ctx, serverCb)
        server = srv
        if (srv == null) {
            say("Could not start the buds side.")
            return
        }
        val ch = BluetoothGattCharacteristic(
            CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_WRITE,
            BluetoothGattCharacteristic.PERMISSION_READ or BluetoothGattCharacteristic.PERMISSION_WRITE
        )
        val svc = BluetoothGattService(SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        svc.addCharacteristic(ch)
        srv.addService(svc)
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addServiceUuid(ParcelUuid(SERVICE_UUID))
            .build()
        adapter?.bluetoothLeAdvertiser?.startAdvertising(settings, data, advCb)
        say("Ready. Tap Find buds to connect to someone's buds.")
    }

    fun stop() {
        stopScan()
        runCatching { adapter?.bluetoothLeAdvertiser?.stopAdvertising(advCb) }
        runCatching { gatt?.close() }
        gatt = null
        runCatching { server?.close() }
        server = null
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
        results.clear()
    }

    /** The code is only ever spoken. It is never logged or shown. */
    private fun speak(code: String): Boolean {
        val t = tts
        if (t == null || !ttsReady) return false
        val said = code.map { it.toString() }.joinToString(", ")
        t.speak("Your code is $said. Again: $said", TextToSpeech.QUEUE_FLUSH, null, "budlock")
        return true
    }

    private val advCb = object : AdvertiseCallback() {
        override fun onStartFailure(errorCode: Int) {
            say("Could not advertise ($errorCode).")
        }
    }

    private fun handleRemote(id: String, text: String): BlResult {
        val now = SystemClock.elapsedRealtime()
        // The link is not encrypted in this demo, so we pass encrypted=true by decision.
        val res = synchronized(core) {
            when {
                text == "R" -> core.request(id, true, now)
                text.length > 1 && text[0] == 'C' -> core.submit(id, text.substring(1), true, now)
                else -> BlResult.ERROR
            }
        }
        if (text == "R" && res == BlResult.OK) say("A phone asked for a code. It is being spoken now.")
        if (text.startsWith("C") && res == BlResult.BLOCKED) say("A phone was blocked for 10 minutes.")
        return res
    }

    private val serverCb = object : BluetoothGattServerCallback() {
        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            val text = String(value ?: ByteArray(0), Charsets.UTF_8)
            val res = handleRemote(device.address, text)
            results[device.address] = res.name
            if (responseNeeded) {
                server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
            }
        }

        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic
        ) {
            val bytes = (results[device.address] ?: "NONE").toByteArray(Charsets.UTF_8)
            val part = if (offset <= bytes.size) bytes.copyOfRange(offset, bytes.size) else ByteArray(0)
            server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, part)
        }
    }

    // ---------- new-phone side ----------

    fun findBuds() {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            status("Bluetooth is not ready.")
            return
        }
        runCatching { gatt?.close() }
        gatt = null
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVICE_UUID)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanning = true
        scanner.startScan(listOf(filter), settings, scanCb)
        status("Looking for buds...")
        handler.postDelayed(scanTimeout, SCAN_TIMEOUT_MS)
    }

    private val scanTimeout = Runnable {
        if (scanning) {
            stopScan()
            status("No buds found. Tap Find buds to try again.")
        }
    }

    private fun stopScan() {
        scanning = false
        handler.removeCallbacks(scanTimeout)
        runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCb) }
    }

    private val scanCb = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handler.post {
                if (!scanning) return@post
                stopScan()
                status("Found buds. Connecting...")
                gatt = result.device.connectGatt(ctx, false, gattCb, BluetoothDevice.TRANSPORT_LE)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            say("Scan failed ($errorCode).")
        }
    }

    fun submitCode(code: String) {
        send("C$code")
    }

    private fun send(text: String) {
        val g = gatt
        val ch = g?.getService(SERVICE_UUID)?.getCharacteristic(CHAR_UUID)
        if (g == null || ch == null) {
            status("Not connected to buds. Tap Find buds first.")
            return
        }
        lastSent = text[0]
        ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        ch.value = text.toByteArray(Charsets.UTF_8)
        g.writeCharacteristic(ch)
    }

    private fun showResult(res: String) {
        val msg = if (lastSent == 'R') {
            when (res) {
                "OK" -> "The buds are speaking a code. Listen, then tap Enter code (30 seconds)."
                "BUSY" -> "The buds are busy with another phone. Try again in 30 seconds."
                "BLOCKED" -> "This phone is blocked for 10 minutes."
                "RATE_LIMITED" -> "Too many requests. Try again later."
                "ERROR" -> "The buds could not speak a code. Is text-to-speech installed on them?"
                else -> "Result: $res"
            }
        } else {
            when (res) {
                "OK" -> "Code accepted. The other phone is releasing the buds. In about 10 seconds, tap Bluetooth below and tap the buds."
                "WRONG" -> "Wrong code. Try again."
                "BLOCKED" -> "Too many wrong tries. Blocked for 10 minutes."
                "EXPIRED" -> "The code expired. Tap Find buds and ask again."
                "NO_REQUEST" -> "No code was requested by this phone. Tap Find buds first."
                else -> "Result: $res"
            }
        }
        say(msg)
    }

    private val gattCb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, st: Int, newState: Int) {
            if (st == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                g.discoverServices()
            } else {
                runCatching { g.close() }
                if (gatt === g) gatt = null
                say("Not connected to the buds.")
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, st: Int) {
            if (st == BluetoothGatt.GATT_SUCCESS && g.getService(SERVICE_UUID) != null) {
                handler.post {
                    status("Found buds. Asking for a code...")
                    send("R")
                }
            } else {
                say("That device is not a BudLock device.")
            }
        }

        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            st: Int
        ) {
            if (st == BluetoothGatt.GATT_SUCCESS) g.readCharacteristic(characteristic) else say("Sending failed.")
        }

        // Android 13 and newer
        override fun onCharacteristicRead(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            st: Int
        ) {
            if (st == BluetoothGatt.GATT_SUCCESS) showResult(String(value, Charsets.UTF_8)) else say("Reading failed.")
        }

        // Android 12 and older
        @Deprecated("Used on Android 12 and older")
        override fun onCharacteristicRead(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            st: Int
        ) {
            if (st == BluetoothGatt.GATT_SUCCESS) {
                showResult(String(characteristic.value ?: ByteArray(0), Charsets.UTF_8))
            } else {
                say("Reading failed.")
            }
        }
    }
}
