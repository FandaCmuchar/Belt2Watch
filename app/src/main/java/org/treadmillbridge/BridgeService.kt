package org.treadmillbridge

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal class BridgeService : Service() {
    inner class Connection : Binder() {
        val service get() = this@BridgeService
    }

    var watchStatus by mutableStateOf("Bridge stopped")
        private set
    var watchSubscribed by mutableStateOf(false)
        private set
    var watches by mutableStateOf<List<WatchPeer>>(emptyList())
        private set
    var preferredWatch by mutableStateOf<BluetoothDevice?>(null)
        private set
    var activeWatch by mutableStateOf<BluetoothDevice?>(null)
        private set
    var pairing by mutableStateOf(false)
        private set
    var running by mutableStateOf(false)
        private set
    var diagnostics by mutableStateOf(false)
        private set
    var preset by mutableStateOf(0.0)
        private set
    var reading by mutableStateOf<TreadmillReading?>(null)
        private set
    var scanStatus by mutableStateOf("")
        private set
    var treadmillStatus by mutableStateOf("Choose a treadmill to get started")
        private set
    var selected by mutableStateOf<Pair<BluetoothDevice, String>?>(null)
        private set
    var remembered by mutableStateOf<BluetoothDevice?>(null)
        private set
    val candidates = mutableStateMapOf<BluetoothDevice, NearbyTreadmill>()

    val outputStatus: String
        get() = when {
            pairing -> if (watchSubscribed) "Watch ready · start a workout to send pace" else "Ready to pair a watch"
            !running -> "Bridge stopped"
            !watchSubscribed -> if (diagnostics) "Simulation selected · waiting for watch" else "Treadmill selected · waiting for watch"
            diagnostics -> "Sending simulated pace"
            reading != null -> "Sending live treadmill pace"
            else -> "Waiting for fresh treadmill data"
        }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var sensor: RscProbe
    private lateinit var treadmill: FtmsProbe
    private val prefs by lazy { getSharedPreferences("bridge", MODE_PRIVATE) }
    private var retryMs = 2000L
    private var lastNotification: String? = null
    private val expireReading = Runnable {
        reading = null
        refreshNotification()
    }
    private val reconnect = Runnable {
        if (running && !diagnostics) selected?.let { treadmill.connect(it.first) }
    }

    override fun onCreate() {
        super.onCreate()
        sensor = RscProbe(this, {
            if (running || pairing) finishSession()
        }, { peers, preferred, recipient ->
            watches = peers
            preferredWatch = preferred
            activeWatch = recipient
            watchSubscribed = recipient != null
            refreshNotification()
        }) { watchStatus = it }
        sensor.selectLive(true)
        treadmill = FtmsProbe(
            this, ::updateReading, { treadmillStatus = it }, { scanStatus = it }, ::scheduleReconnect
        ) { device, result ->
            val previous = candidates[device]
            candidates[device] = if (previous == null) result else result.copy(
                name = result.name.takeUnless { it == "Unnamed device" } ?: previous.name,
                rssiDbm = (previous.rssiDbm * 3 + result.rssiDbm) / 4,
                transmitPowerDbm = result.transmitPowerDbm ?: previous.transmitPowerDbm,
                advertisesFtms = result.advertisesFtms || previous.advertisesFtms
            )
        }
        val adapter = getSystemService(BluetoothManager::class.java).adapter
        val address = prefs.getString("address", null)
        val name = prefs.getString("name", null)
        if (adapter != null && address != null && name != null && android.bluetooth.BluetoothAdapter.checkBluetoothAddress(address)) {
            val device = adapter.getRemoteDevice(address)
            remembered = device
            selected = device to name
            treadmillStatus = "Ready to connect"
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Active treadmill bridge", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onBind(intent: Intent): Binder = Connection()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            START -> if (!running) startSession(pairOnly = false)
            PAIR -> if (!running && !pairing) startSession(pairOnly = true)
            STOP -> stopBridge()
            else -> if (!running && !pairing) stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun startSession(pairOnly: Boolean) {
        val missingBluetoothPermission = Build.VERSION.SDK_INT >= 31 && (
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED ||
                checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) != PackageManager.PERMISSION_GRANTED
            )
        if ((!pairOnly && !diagnostics && selected == null) || missingBluetoothPermission) {
            watchStatus = "Select a source and allow Nearby devices."
            if (!pairing) stopSelf()
            return
        }
        val alreadyAdvertising = pairing
        pairing = pairOnly
        running = !pairOnly
        if (!alreadyAdvertising) watchStatus = "Starting Bluetooth sensor…"
        try {
            val status = outputStatus
            val foregroundNotification = notification(status)
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, foregroundNotification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(NOTIFICATION_ID, foregroundNotification)
            }
            lastNotification = status
            sensor.transmitEnabled = running
            if (!alreadyAdvertising) sensor.start()
            if (running && !diagnostics) selected?.let { treadmill.connect(it.first) }
        } catch (_: SecurityException) {
            stopBridge()
            watchStatus = "Nearby devices permission is required."
        }
    }

    fun chooseWatch(device: BluetoothDevice?) = sensor.chooseWatch(device)

    fun scan() {
        candidates.clear()
        treadmill.scan()
    }

    fun stopScan() {
        treadmill.endScan()
        scanStatus = ""
    }

    fun select(device: BluetoothDevice, name: String) {
        stopScan()
        candidates.clear()
        if (device == selected?.first && running && !diagnostics) return
        handler.removeCallbacks(reconnect)
        retryMs = 2000L
        treadmill.stop()
        selected = device to name
        treadmillStatus = "Ready to connect"
        if (running) {
            if (diagnostics) useTreadmill() else treadmill.connect(device)
        }
    }

    fun useSimulation(speed: Double) {
        preset = speed
        sensor.speed = speed
        if (!diagnostics) {
            diagnostics = true
            handler.removeCallbacks(reconnect)
            treadmill.stop()
            candidates.clear()
            sensor.selectLive(false)
            treadmillStatus = idleTreadmillStatus()
            refreshNotification()
        }
    }

    fun useTreadmill() {
        if (!diagnostics) return
        diagnostics = false
        sensor.selectLive(true)
        refreshNotification()
        if (running) {
            val device = selected?.first
            if (device == null) stopBridge() else treadmill.connect(device)
        }
    }

    fun stopBridge() {
        finishSession()
        sensor.stop()
        watchStatus = "Bridge stopped"
    }

    private fun finishSession() {
        running = false
        pairing = false
        sensor.transmitEnabled = false
        handler.removeCallbacks(reconnect)
        retryMs = 2000L
        treadmill.stop()
        treadmillStatus = idleTreadmillStatus()
        stopForeground(STOP_FOREGROUND_REMOVE)
        lastNotification = null
        stopSelf()
    }

    private fun idleTreadmillStatus(): String =
        if (selected == null) "Choose a treadmill to get started" else "Ready to connect"

    private fun scheduleReconnect() {
        if (!running || diagnostics || selected == null) return
        treadmillStatus += " Retrying in ${retryMs / 1000} s."
        handler.removeCallbacks(reconnect)
        handler.postDelayed(reconnect, retryMs)
        retryMs = (retryMs * 2).coerceAtMost(30000)
    }

    private fun updateReading(value: TreadmillReading?) {
        reading = value
        sensor.updateTreadmillSpeed(value?.speedKmh)
        handler.removeCallbacks(expireReading)
        if (value != null) {
            retryMs = 2000L
            selected?.let { (device, name) ->
                if (device != remembered) {
                    remembered = device
                    prefs.edit().putString("address", device.address).putString("name", name).apply()
                }
            }
            handler.postDelayed(expireReading, SPEED_TIMEOUT_MS)
        }
        refreshNotification()
    }

    private fun refreshNotification() {
        if (!running && !pairing) return
        val status = outputStatus
        if (status == lastNotification) return
        lastNotification = status
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(status))
    }

    private fun notification(status: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }, PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 0, Intent(this, BridgeService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_bridge_status)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(status)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .build()
    }

    override fun onDestroy() {
        running = false
        pairing = false
        sensor.stop()
        treadmill.stop()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        const val START = "org.treadmillbridge.START"
        const val PAIR = "org.treadmillbridge.PAIR"
        private const val STOP = "org.treadmillbridge.STOP"
        private const val CHANNEL = "bridge"
        private const val NOTIFICATION_ID = 1
    }
}
