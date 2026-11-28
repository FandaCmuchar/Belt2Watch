package org.treadmillbridge

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.os.SystemClock
import android.util.Log
import java.util.UUID

internal fun bluetoothUuid(shortId: String): UUID =
    UUID.fromString("0000$shortId-0000-1000-8000-00805f9b34fb")

internal data class WatchPeer(
    val device: BluetoothDevice,
    val label: String,
    val subscribed: Boolean
)

@SuppressLint("MissingPermission")
internal class RscProbe(
    context: Context,
    private val onStopped: () -> Unit,
    private val onWatchesChanged: (List<WatchPeer>, BluetoothDevice?, BluetoothDevice?) -> Unit,
    private val report: (String) -> Unit
) {
    private val manager = context.getSystemService(BluetoothManager::class.java)
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var session: Session? = null
    var speed = 0.0
    var transmitEnabled = false
    var live = false
        private set
    private var sample: Pair<Double, Long>? = null

    fun selectLive(enabled: Boolean) {
        live = enabled
    }

    fun updateTreadmillSpeed(speedKmh: Double?) {
        sample = speedKmh?.let { it to SystemClock.elapsedRealtime() }
    }

    private fun currentMeasurement(): ByteArray? {
        if (!transmitEnabled) return null
        if (!live) return diagnosticMeasurement(speed)
        val (speedKmh, receivedAt) = sample ?: return null
        if (SystemClock.elapsedRealtime() - receivedAt >= SPEED_TIMEOUT_MS) return null
        return speedMeasurement(speedKmh)
    }

    fun chooseWatch(device: BluetoothDevice?) {
        session?.chooseWatch(device)
    }

    fun start() {
        if (session != null) return
        try {
            val adapter = manager.adapter
            val advertiser = adapter?.bluetoothLeAdvertiser
            if (advertiser == null) {
                onStopped()
                report("Enable Bluetooth and check BLE advertising support.")
                return
            }
            val active = Session(advertiser)
            session = active
            active.open()
        } catch (failure: SecurityException) {
            stop()
            report("Nearby devices permission is required.")
        }
    }

    fun stop() {
        val active = session
        session = null
        onStopped()
        onWatchesChanged(emptyList(), null, null)
        if (active == null) return
        handler.removeCallbacks(active.tick)
        runCatching { active.advertiser.stopAdvertising(active.advertisingCallback) }
        runCatching { active.server?.close() }
    }

    private inner class Session(val advertiser: BluetoothLeAdvertiser) {
        var server: BluetoothGattServer? = null
        private val feature = bluetoothUuid("2a54")
        private val cccd = bluetoothUuid("2902")
        private val serviceId = bluetoothUuid("1814")
        private val measurement = BluetoothGattCharacteristic(
            bluetoothUuid("2a53"), BluetoothGattCharacteristic.PROPERTY_NOTIFY, 0
        )
        private val connected = linkedSetOf<BluetoothDevice>()
        private val subscribers = linkedSetOf<BluetoothDevice>()
        private var preferred: BluetoothDevice? = null
        private var inFlight: BluetoothDevice? = null

        private fun recipient(): BluetoothDevice? {
            val chosen = preferred
            return if (chosen == null) subscribers.firstOrNull() else chosen.takeIf { it in subscribers }
        }

        fun chooseWatch(device: BluetoothDevice?) {
            if (device != null && device !in connected) return
            preferred = device
            publishWatches()
        }

        private fun publishWatches() {
            val watches = connected.map { device ->
                val label = device.name?.takeIf { it.isNotBlank() }
                    ?: "Watch · ${device.address.takeLast(5)}"
                WatchPeer(device, label, device in subscribers)
            }
            onWatchesChanged(watches, preferred, recipient())
        }
        val tick = object : Runnable {
            override fun run() {
                if (session !== this@Session) return
                val peer = recipient()
                try {
                    val payload = currentMeasurement()
                    if (peer != null && inFlight == null && payload != null) {
                        if (notifyPeer(peer, payload)) inFlight = peer
                        else Log.w("RscProbe", "Speed notification rejected")
                    }
                    handler.postDelayed(this, 1000)
                } catch (failure: SecurityException) {
                    fail("Nearby devices permission was revoked.")
                }
            }
        }
        @Suppress("DEPRECATION")
        private fun notifyPeer(peer: BluetoothDevice, payload: ByteArray): Boolean {
            val gattServer = server ?: return false
            return if (Build.VERSION.SDK_INT >= 33) {
                gattServer.notifyCharacteristicChanged(peer, measurement, false, payload) == BluetoothStatusCodes.SUCCESS
            } else {
                measurement.value = payload
                gattServer.notifyCharacteristicChanged(peer, measurement, false)
            }
        }

        val advertisingCallback = object : AdvertiseCallback() {
            override fun onStartSuccess(settings: AdvertiseSettings) = dispatch {
                report("Ready to pair. Add the bridge from your watch’s sensor menu.")
            }

            override fun onStartFailure(errorCode: Int) = dispatch {
                Log.w("RscProbe", "Advertising failed: $errorCode")
                fail("Could not make the bridge visible to your watch.")
            }
        }

        private fun dispatch(action: () -> Unit) {
            handler.post {
                if (session === this@Session) {
                    try { action() } catch (failure: SecurityException) {
                        fail("Nearby devices permission was revoked.")
                    }
                }
            }
        }

        private fun fail(message: String) {
            stop()
            report(message)
        }

        fun open() {
            val service = BluetoothGattService(serviceId, BluetoothGattService.SERVICE_TYPE_PRIMARY)
            measurement.addDescriptor(BluetoothGattDescriptor(
                cccd, BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
            ))
            service.addCharacteristic(measurement)
            service.addCharacteristic(BluetoothGattCharacteristic(
                feature, BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ
            ))
            server = manager.openGattServer(appContext, callback)
            if (server?.addService(service) != true) fail("Could not set up the watch connection.")
            else handler.post(tick)
        }

        private fun respond(device: BluetoothDevice, request: Int, offset: Int, value: ByteArray?) {
            val status = when {
                value == null -> BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED
                offset !in 0..value.size -> BluetoothGatt.GATT_INVALID_OFFSET
                else -> BluetoothGatt.GATT_SUCCESS
            }
            server?.sendResponse(device, request, status, offset,
                if (status == BluetoothGatt.GATT_SUCCESS) value?.copyOfRange(offset, value.size) else null)
        }

        private val callback = object : BluetoothGattServerCallback() {
            override fun onServiceAdded(status: Int, service: BluetoothGattService) = dispatch {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    Log.w("RscProbe", "Service registration failed: $status")
                    fail("Could not set up the watch connection.")
                } else {
                    val settings = AdvertiseSettings.Builder().setConnectable(true).build()
                    val data = AdvertiseData.Builder().addServiceUuid(ParcelUuid(serviceId)).build()
                    val name = manager.adapter.name.orEmpty()
                    val response = AdvertiseData.Builder()
                        .setIncludeDeviceName(name.toByteArray().size in 1..29).build()
                    advertiser.startAdvertising(settings, data, response, advertisingCallback)
                }
            }

            override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) = dispatch {
                Log.i("RscProbe", "Connection status=$status state=$newState")
                when (newState) {
                    BluetoothGatt.STATE_CONNECTED -> {
                        connected.add(device)
                        publishWatches()
                        if (recipient() == null) report("Watch connected. Start an activity to receive speed.")
                    }
                    BluetoothGatt.STATE_DISCONNECTED -> {
                        connected.remove(device)
                        subscribers.remove(device)
                        if (inFlight == device) inFlight = null
                        publishWatches()
                        if (recipient() == null) report("Waiting for the watch to request speed.")
                    }
                }
            }

            override fun onCharacteristicReadRequest(
                device: BluetoothDevice, requestId: Int, offset: Int, characteristic: BluetoothGattCharacteristic
            ) = dispatch {
                respond(device, requestId, offset, if (characteristic.uuid == feature) byteArrayOf(0, 0) else null)
            }

            override fun onDescriptorReadRequest(
                device: BluetoothDevice, requestId: Int, offset: Int, descriptor: BluetoothGattDescriptor
            ) = dispatch {
                val value = if (device in subscribers) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    else BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
                respond(device, requestId, offset, if (descriptor.uuid == cccd) value else null)
            }

            override fun onDescriptorWriteRequest(
                device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor,
                preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray
            ) = dispatch {
                val enable = value.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                val disable = value.contentEquals(BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE)
                val status = when {
                    descriptor.uuid != cccd || preparedWrite -> BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED
                    offset != 0 -> BluetoothGatt.GATT_INVALID_OFFSET
                    !enable && !disable -> BluetoothGatt.GATT_FAILURE
                    else -> BluetoothGatt.GATT_SUCCESS
                }
                if (responseNeeded) server?.sendResponse(device, requestId, status, offset, null)
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    connected.add(device)
                    if (enable) subscribers.add(device) else subscribers.remove(device)
                    publishWatches()
                    if (recipient() == null) report("Waiting for the watch to request speed.")
                }
            }

            override fun onNotificationSent(device: BluetoothDevice, status: Int) = dispatch {
                if (device == inFlight) inFlight = null
                if (status != BluetoothGatt.GATT_SUCCESS) Log.w("RscProbe", "Notification status=$status")
            }
        }
    }
}
