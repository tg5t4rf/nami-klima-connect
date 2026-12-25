package com.tg5t4rf.namiklimaconnect

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper

/**
 * Read-only BLE GATT discovery. It lists service and characteristic UUIDs
 * and their read/notify/indicate capabilities. It never reads or writes
 * characteristic values and never sends scooter-control commands.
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

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice) {
        close()
        connectionTimedOut = false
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
                            onStatus("Connected · discovering services…")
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

                override fun onServicesDiscovered(
                    bluetoothGatt: BluetoothGatt,
                    status: Int
                ) {
                    if (connectionTimedOut) return
                    cancelConnectionTimeout()
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        onStatus("Service discovery failed (code $status)")
                        return
                    }
                    val lines = mutableListOf<String>()
                    bluetoothGatt.services.forEach { service ->
                        lines.add("Service: ${service.uuid}")
                        service.characteristics.forEach { characteristic ->
                            val properties = characteristic.properties
                            val flags = mutableListOf<String>()
                            if (properties and 0x02 != 0) flags.add("READ")
                            if (properties and 0x10 != 0) flags.add("NOTIFY")
                            if (properties and 0x20 != 0) flags.add("INDICATE")
                            lines.add("  Characteristic: ${characteristic.uuid} · ${if (flags.isEmpty()) "no read/notify" else flags.joinToString("/")}")
                        }
                    }
                    onServices(lines)
                    onStatus("Connected · ${bluetoothGatt.services.size} services found · inspection only")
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

    private fun cancelConnectionTimeout() {
        connectionTimeout?.let(mainHandler::removeCallbacks)
        connectionTimeout = null
    }

    @SuppressLint("MissingPermission")
    fun close() {
        connectionTimedOut = true
        cancelConnectionTimeout()
        try {
            gatt?.disconnect()
        } catch (_: Exception) {
        }
        try {
            gatt?.close()
        } catch (_: Exception) {
        }
        gatt = null
    }
}
