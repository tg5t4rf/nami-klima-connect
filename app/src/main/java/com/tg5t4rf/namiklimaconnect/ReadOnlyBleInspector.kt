package com.tg5t4rf.namiklimaconnect

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.ArrayDeque
import java.util.UUID

/**
 * Read-only BLE inspection. Reads readable characteristics and subscribes to
 * standard notifications/indications. It never writes scooter control values.
 */
internal class ReadOnlyBleInspector(
    private val context: Context,
    private val onStatus: (String) -> Unit,
    private val onServices: (List<String>) -> Unit
) {
    private var gatt: BluetoothGatt? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var connectionTimeout: Runnable? = null
    @Volatile private var connectionTimedOut = false
    private val readQueue = ArrayDeque<BluetoothGattCharacteristic>()
    private val updateQueue = ArrayDeque<BluetoothGattCharacteristic>()
    private val displayLines = mutableListOf<String>()

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice) {
        close()
        connectionTimedOut = false
        displayLines.clear()
        onServices(emptyList())
        onStatus("Connecting to selected Bluetooth device…")
        try {
            val connectedGatt = device.connectGatt(context, false, object : BluetoothGattCallback() {
                override fun onConnectionStateChange(
                    bluetoothGatt: BluetoothGatt,
                    status: Int,
                    newState: Int
                ) {
                    if (connectionTimedOut) return
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        cancelConnectionTimeout()
                        onStatus("Connection failed (code $status)")
                        close()
                        return
                    }
                    when (newState) {
                        BluetoothProfile.STATE_CONNECTED -> {
                            onStatus("Connected · discovering scooter services…")
                            try {
                                bluetoothGatt.discoverServices()
                            } catch (_: SecurityException) {
                                cancelConnectionTimeout()
                                onStatus("Bluetooth connect permission is required")
                                close()
                            }
                        }
                        BluetoothProfile.STATE_DISCONNECTED -> {
                            cancelConnectionTimeout()
                            onStatus("Disconnected")
                            onServices(emptyList())
                            close()
                        }
                    }
                }

                override fun onServicesDiscovered(bluetoothGatt: BluetoothGatt, status: Int) {
                    if (connectionTimedOut) return
                    cancelConnectionTimeout()
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        onStatus("Service discovery failed (code $status)")
                        return
                    }
                    readQueue.clear()
                    updateQueue.clear()
                    displayLines.clear()
                    bluetoothGatt.services.forEach { service ->
                        displayLines.add("Service: ${service.uuid}")
                        service.characteristics.forEach { characteristic ->
                            val props = characteristic.properties
                            val flags = mutableListOf<String>()
                            if (props and BluetoothGattCharacteristic.PROPERTY_READ != 0) flags.add("READ")
                            if (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) flags.add("NOTIFY")
                            if (props and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) flags.add("INDICATE")
                            displayLines.add("  Characteristic: ${characteristic.uuid} · ${if (flags.isEmpty()) "no read/notify" else flags.joinToString("/")}")
                            if (props and BluetoothGattCharacteristic.PROPERTY_READ != 0) readQueue.add(characteristic)
                            if (props and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0) {
                                updateQueue.add(characteristic)
                            }
                        }
                    }
                    onServices(displayLines.toList())
                    onStatus("Connected · ${bluetoothGatt.services.size} services · preparing live updates")
                    enableNextUpdate(bluetoothGatt)
                }

                override fun onDescriptorWrite(
                    bluetoothGatt: BluetoothGatt,
                    descriptor: BluetoothGattDescriptor,
                    status: Int
                ) {
                    if (connectionTimedOut || gatt !== bluetoothGatt) return
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        displayLines.add("  Live updates unavailable for ${descriptor.characteristic.uuid} (code $status)")
                        onServices(displayLines.toList())
                    }
                    enableNextUpdate(bluetoothGatt)
                }

                @Deprecated("Deprecated on Android 13; retained for older devices")
                override fun onCharacteristicRead(
                    bluetoothGatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    status: Int
                ) {
                    handleReadResult(bluetoothGatt, characteristic, characteristic.value, status)
                }

                override fun onCharacteristicRead(
                    bluetoothGatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    value: ByteArray,
                    status: Int
                ) {
                    handleReadResult(bluetoothGatt, characteristic, value, status)
                }

                @Deprecated("Deprecated on Android 13; retained for older devices")
                override fun onCharacteristicChanged(
                    bluetoothGatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic
                ) {
                    handleUpdate(characteristic, characteristic.value)
                }

                override fun onCharacteristicChanged(
                    bluetoothGatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    value: ByteArray
                ) {
                    handleUpdate(characteristic, value)
                }
            })
            if (connectedGatt == null) {
                onStatus("Could not open a Bluetooth connection to this device")
                return
            }
            gatt = connectedGatt
            val timeout = Runnable {
                connectionTimedOut = true
                onStatus("Connection timed out · check that the device is nearby and available")
                close()
            }
            connectionTimeout = timeout
            mainHandler.postDelayed(timeout, 18_000L)
        } catch (_: SecurityException) {
            cancelConnectionTimeout()
            onStatus("Bluetooth connect permission is required")
        } catch (_: Exception) {
            cancelConnectionTimeout()
            onStatus("Could not connect to this Bluetooth device")
        }
    }

    @SuppressLint("MissingPermission")
    private fun readNext(bluetoothGatt: BluetoothGatt) {
        if (connectionTimedOut || gatt !== bluetoothGatt) return
        val next = readQueue.pollFirst() ?: run {
            onStatus("Connected · initial read complete · waiting for live updates")
            return
        }
        try {
            if (!bluetoothGatt.readCharacteristic(next)) {
                displayLines.add("  Read unavailable: ${next.uuid}")
                onServices(displayLines.toList())
                readNext(bluetoothGatt)
            }
        } catch (_: SecurityException) {
            onStatus("Bluetooth connect permission is required to read data")
        }
    }

    private fun handleReadResult(
        bluetoothGatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray?,
        status: Int
    ) {
        if (connectionTimedOut || gatt !== bluetoothGatt) return
        appendValue(characteristic, value, status, "READ")
        readNext(bluetoothGatt)
    }

    private fun handleUpdate(characteristic: BluetoothGattCharacteristic, value: ByteArray?) {
        if (connectionTimedOut) return
        appendValue(characteristic, value, BluetoothGatt.GATT_SUCCESS, "LIVE")
    }

    private fun appendValue(
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray?,
        status: Int,
        source: String
    ) {
        val prefix = "  ${source} ${characteristic.uuid}: "
        val line = if (status != BluetoothGatt.GATT_SUCCESS) {
            prefix + "failed (code $status)"
        } else if (value == null || value.isEmpty()) {
            prefix + "empty value"
        } else {
            prefix + value.joinToString(" ") { "%02X".format(it) }
        }
        val oldIndex = displayLines.indexOfFirst { it.startsWith(prefix) }
        if (oldIndex >= 0) displayLines[oldIndex] = line else displayLines.add(line)
        onServices(displayLines.toList())
    }

    @SuppressLint("MissingPermission")
    private fun enableNextUpdate(bluetoothGatt: BluetoothGatt) {
        if (connectionTimedOut || gatt !== bluetoothGatt) return
        val characteristic = updateQueue.pollFirst() ?: run {
            onStatus("Connected · live update setup complete · reading available data")
            readNext(bluetoothGatt)
            return
        }
        try {
            if (!bluetoothGatt.setCharacteristicNotification(characteristic, true)) {
                displayLines.add("  Could not enable live updates: ${characteristic.uuid}")
                onServices(displayLines.toList())
                enableNextUpdate(bluetoothGatt)
                return
            }
            val descriptor = characteristic.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
            if (descriptor == null) {
                displayLines.add("  No client configuration descriptor: ${characteristic.uuid}")
                onServices(displayLines.toList())
                enableNextUpdate(bluetoothGatt)
                return
            }
            val value = if (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0)
                BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            else BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            val queued = if (Build.VERSION.SDK_INT >= 33) {
                bluetoothGatt.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                descriptor.value = value
                @Suppress("DEPRECATION")
                bluetoothGatt.writeDescriptor(descriptor)
            }
            if (!queued) {
                displayLines.add("  Could not queue live update setup: ${characteristic.uuid}")
                onServices(displayLines.toList())
                enableNextUpdate(bluetoothGatt)
            }
        } catch (_: SecurityException) {
            onStatus("Bluetooth permission is required to enable live read-only updates")
        } catch (_: Exception) {
            displayLines.add("  Live updates unavailable: ${characteristic.uuid}")
            onServices(displayLines.toList())
            enableNextUpdate(bluetoothGatt)
        }
    }

    private fun cancelConnectionTimeout() {
        connectionTimeout?.let(mainHandler::removeCallbacks)
        connectionTimeout = null
    }

    @SuppressLint("MissingPermission")
    fun close() {
        connectionTimedOut = true
        cancelConnectionTimeout()
        readQueue.clear()
        updateQueue.clear()
        try { gatt?.disconnect() } catch (_: Exception) { }
        try { gatt?.close() } catch (_: Exception) { }
        gatt = null
    }
}
