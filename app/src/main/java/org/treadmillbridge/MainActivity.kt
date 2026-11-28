package org.treadmillbridge

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {
    private var bridge by mutableStateOf<BridgeService?>(null)
    private var error by mutableStateOf<String?>(null)
    private var bound = false
    private var pendingAction = BridgeService.START

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            bridge = (binder as BridgeService.Connection).service
        }

        override fun onServiceDisconnected(name: ComponentName) {
            bridge = null
        }
    }

    private val scanPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it.isNotEmpty() && it.values.all { granted -> granted }) bridge?.scan()
        else error = if (Build.VERSION.SDK_INT >= 31) "Allow Nearby devices to scan."
        else "Allow Location to find Bluetooth treadmills on this Android version."
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        startBridge()
    }

    private val bridgePermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it.isEmpty() || !it.values.all { granted -> granted }) {
            error = "Allow Nearby devices to start the bridge."
        } else if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !getPreferences(MODE_PRIVATE).getBoolean("asked_notifications", false)
        ) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("asked_notifications", true).apply()
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else startBridge()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingAction = savedInstanceState?.getString("bridge_action") ?: BridgeService.START
        enableEdgeToEdge()
        bound = bindService(Intent(this, BridgeService::class.java), connection, Context.BIND_AUTO_CREATE)
        setContent {
            bridge?.let { session ->
                BridgeScreen(
                    treadmillName = session.selected?.second,
                    treadmillStatus = session.treadmillStatus,
                    scanStatus = session.scanStatus,
                    onStopScan = session::stopScan,
                    watchStatus = session.watchStatus,
                    watchSubscribed = session.watchSubscribed,
                    watches = session.watches,
                    preferredWatch = session.preferredWatch,
                    activeWatch = session.activeWatch,
                    onChooseWatch = session::chooseWatch,
                    outputStatus = session.outputStatus,
                    error = error,
                    reading = session.reading,
                    running = session.running,
                    pairing = session.pairing,
                    onPairWatch = {
                        if (!session.running && !session.pairing) requestBridgeStart(BridgeService.PAIR)
                    },
                    onStopPairing = session::stopBridge,
                    diagnostics = session.diagnostics,
                    preset = session.preset,
                    candidates = session.candidates.entries.sortedWith(
                        compareByDescending<Map.Entry<android.bluetooth.BluetoothDevice, NearbyTreadmill>> {
                            it.key == session.remembered
                        }.thenByDescending { it.value.likelyTreadmill }.thenByDescending { it.value.rssiDbm }
                    ),
                    remembered = session.remembered,
                    onScan = {
                        error = null
                        scanPermissions.launch(
                            if (Build.VERSION.SDK_INT >= 31) {
                                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
                            } else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                        )
                    },
                    onSelect = session::select,
                    onToggleBridge = {
                        error = null
                        if (session.running) session.stopBridge()
                        else requestBridgeStart()
                    },
                    onUseTreadmill = session::useTreadmill,
                    onConfirmSimulation = { speed ->
                        session.useSimulation(speed)
                        if (!session.running) requestBridgeStart()
                    }
                )
            }
        }
    }

    private fun requestBridgeStart(action: String = BridgeService.START) {
        pendingAction = action
        error = null
        if (Build.VERSION.SDK_INT >= 31) {
            bridgePermissions.launch(arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE
            ))
        } else startBridge()
    }

    private fun startBridge() {
        if (bridge == null) return
        try {
            startForegroundService(Intent(this, BridgeService::class.java).setAction(pendingAction))
        } catch (_: IllegalStateException) {
            error = "Open the app and try again."
        } catch (_: SecurityException) {
            error = "Allow Nearby devices to start the bridge."
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("bridge_action", pendingAction)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        if (bound) unbindService(connection)
        super.onDestroy()
    }
}
