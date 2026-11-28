package org.treadmillbridge

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log

@SuppressLint("MissingPermission")
internal class FtmsProbe(
    private val context: Context,
    private val onReading: (TreadmillReading?) -> Unit,
    private val report: (String) -> Unit,
    private val reportScan: (String) -> Unit,
    private val onRetryableFailure: () -> Unit,
    private val found: (BluetoothDevice, NearbyTreadmill) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private val adapter = context.getSystemService(BluetoothManager::class.java).adapter
    private var scanning = false
    private var gatt: BluetoothGatt? = null
    private var samples = 0
    private val ftms = bluetoothUuid("1826")
    private val treadmillData = bluetoothUuid("2acd")
    private val cccd = bluetoothUuid("2902")
    private val stopScan = Runnable {
        endScan()
        reportScan("Scan finished. Choose a treadmill.")
    }
    private val timeout = Runnable { fail("The treadmill took too long to respond.", retry = true) }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handler.post {
                if (!scanning) return@post
                val record = result.scanRecord
                val name = record?.deviceName
                val advertisesFtms = record?.serviceUuids?.any { it.uuid == ftms } == true
                if (result.isConnectable) {
                    val transmitPower = result.txPower.takeUnless { it == ScanResult.TX_POWER_NOT_PRESENT }
                        ?: record?.txPowerLevel?.takeUnless { it == Int.MIN_VALUE }
                    found(result.device, NearbyTreadmill(
                        name ?: "Unnamed device",
                        result.rssi,
                        transmitPower,
                        advertisesFtms
                    ))
                }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            handler.post {
                if (scanning) {
                    endScan()
                    Log.w("FtmsProbe", "Scan failed: $errorCode")
                    reportScan("Could not scan for nearby treadmills.")
                }
            }
        }
    }

    fun scan() {
        endScan()
        try {
            val scanner = adapter?.bluetoothLeScanner
            if (scanner == null) {
                reportScan("Enable Bluetooth to scan.")
                return
            }
            scanning = true
            scanner.startScan(scanCallback)
            handler.postDelayed(stopScan, 8000)
            reportScan("Scanning for treadmills…")
        } catch (error: SecurityException) {
            endScan()
            reportScan("Allow Nearby devices to scan.")
        }
    }

    fun connect(device: BluetoothDevice) {
        closeConnection()
        try {
            gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            if (gatt == null) fail("Could not connect to the treadmill.", retry = true)
            else {
                report("Connecting to treadmill…")
                handler.postDelayed(timeout, 15000)
            }
        } catch (error: SecurityException) {
            fail("Nearby devices permission is required to connect.")
        }
    }

    fun endScan() {
        handler.removeCallbacks(stopScan)
        if (scanning) runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        scanning = false
    }

    fun stop() {
        endScan()
        closeConnection()
    }

    private fun closeConnection() {
        handler.removeCallbacks(timeout)
        onReading(null)
        val active = gatt
        gatt = null
        runCatching { active?.close() }
    }

    private fun fail(message: String, retry: Boolean = false) {
        closeConnection()
        report(message)
        if (retry) onRetryableFailure()
    }

    private fun dispatch(client: BluetoothGatt, action: () -> Unit) {
        handler.post {
            if (gatt === client) {
                try { action() } catch (error: SecurityException) {
                    fail("Nearby devices permission was revoked.")
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun enableNotifications(client: BluetoothGatt, descriptor: BluetoothGattDescriptor): Boolean {
        val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        return if (Build.VERSION.SDK_INT >= 33) {
            client.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS
        } else {
            descriptor.value = value
            client.writeDescriptor(descriptor)
        }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(client: BluetoothGatt, status: Int, newState: Int) =
            dispatch(client) {
                when {
                    status != BluetoothGatt.GATT_SUCCESS -> {
                        Log.w("FtmsProbe", "Connection failed: $status")
                        fail("Could not connect to the treadmill.", retry = true)
                    }
                    newState == BluetoothGatt.STATE_DISCONNECTED -> fail("Treadmill disconnected.", retry = true)
                    newState == BluetoothGatt.STATE_CONNECTED -> {
                        if (!client.discoverServices()) fail("Could not read the treadmill’s features.", retry = true)
                    }
                }
            }

        override fun onServicesDiscovered(client: BluetoothGatt, status: Int) = dispatch(client) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.w("FtmsProbe", "Service discovery failed: $status")
                fail("Could not read the treadmill’s features.", retry = true)
            } else {
                val data = client.getService(ftms)?.getCharacteristic(treadmillData)
                val descriptor = data?.getDescriptor(cccd)
                if (data == null || descriptor == null) fail("This device doesn’t offer compatible treadmill speed data.")
                else if (!client.setCharacteristicNotification(data, true) || !enableNotifications(client, descriptor)) {
                    fail("Could not set up live treadmill updates.")
                }
            }
        }

        override fun onDescriptorWrite(client: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) =
            dispatch(client) {
                handler.removeCallbacks(timeout)
                samples = 0
                if (status == BluetoothGatt.GATT_SUCCESS) report("Treadmill connected. Waiting for speed data.")
                else {
                    Log.w("FtmsProbe", "Subscription failed: $status")
                    fail("The treadmill couldn’t start sending speed data.")
                }
            }

        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onCharacteristicChanged(client: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33) {
                val payload = characteristic.value?.copyOf() ?: return
                receiveMeasurement(client, characteristic, payload)
            }
        }

        override fun onCharacteristicChanged(
            client: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray
        ) = receiveMeasurement(client, characteristic, value)
    }

    private fun receiveMeasurement(
        client: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray
    ) = dispatch(client) {
        if (characteristic.uuid == treadmillData) {
            val hex = value.joinToString(" ") { "%02x".format(it.toInt() and 0xff) }
            decodeTreadmillReading(value)?.let(onReading)
            samples++
            Log.i("FtmsProbe", "Packet $samples: $hex")
        }
    }
}
