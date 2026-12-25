package com.tg5t4rf.namiklimaconnect

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothProfile
import android.content.Context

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

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice) {
        close()
        onServices(emptyList())
        onStatus("Connecting to selected Bluetooth device…")
        try {
            gatt = device.connectGatt(context, false, object : BluetoothGattCallback() {
                override fun onConnectionStateChange(
                    bluetoothGatt: BluetoothGatt,
                    status: Int,
                    newState: Int
                ) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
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
                                onStatus("Bluetooth connect permission is required")
                                close()
                            }
                        }
                        BluetoothProfile.STATE_DISCONNECTED -> {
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
        } catch (_: SecurityException) {
            onStatus("Bluetooth connect permission is required")
        } catch (_: Exception) {
            onStatus("Could not connect to this Bluetooth device")
        }
    }

    @SuppressLint("MissingPermission")
    fun close() {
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
