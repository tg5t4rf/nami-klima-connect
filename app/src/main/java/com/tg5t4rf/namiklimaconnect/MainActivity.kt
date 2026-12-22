package com.tg5t4rf.namiklimaconnect

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Background = Color(0xFF08090C)
private val Panel = Color(0xFF15171D)
private val Muted = Color(0xFF9297A3)
private val Red = Color(0xFFE32636)
private val White = Color(0xFFF7F7F8)

class MainActivity : ComponentActivity() {
    private lateinit var permissionLauncher: ActivityResultLauncher<Array<String>>
    private var bleScanner: BluetoothLeScanner? = null
    private var scanCallback: ScanCallback? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var stopScanTask: Runnable? = null

    private val foundDevices = mutableStateListOf<String>()
    private val devicePositions = mutableMapOf<String, Int>()
    private var isScanning by mutableStateOf(false)
    private var scanStatus by mutableStateOf("Ready to scan nearby Bluetooth devices")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        permissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { results ->
            if (results.values.all { it }) {
                startReadOnlyScan()
            } else {
                isScanning = false
                scanStatus = "Bluetooth scan permission was not granted"
            }
        }

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Background
                ) {
                    NamiDashboard(
                        scanStatus = scanStatus,
                        foundDevices = foundDevices,
                        isScanning = isScanning,
                        onScanClick = { requestScanPermissionAndStart() }
                    )
                }
            }
        }
    }

    private fun requestScanPermissionAndStart() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        val missing = permissions.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isEmpty()) {
            startReadOnlyScan()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    @Suppress("MissingPermission")
    private fun startReadOnlyScan() {
        stopReadOnlyScan()
        foundDevices.clear()
        devicePositions.clear()
        isScanning = true
        scanStatus = "Scanning for 10 seconds…"

        val manager = getSystemService(BluetoothManager::class.java)
        val scanner = manager?.adapter?.bluetoothLeScanner
        if (scanner == null) {
            isScanning = false
            scanStatus = "Bluetooth is unavailable or turned off"
            return
        }

        bleScanner = scanner
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val deviceKey = result.device.address
                val deviceName = result.scanRecord?.deviceName ?: "Unnamed Bluetooth device"
                val item = "$deviceName · ${result.rssi} dBm"
                runOnUiThread {
                    val existingPosition = devicePositions[deviceKey]
                    if (existingPosition == null) {
                        devicePositions[deviceKey] = foundDevices.size
                        foundDevices.add(item)
                    } else if (existingPosition < foundDevices.size) {
                        foundDevices[existingPosition] = item
                    }
                }
            }

            override fun onScanFailed(errorCode: Int) {
                runOnUiThread {
                    isScanning = false
                    scanStatus = "Bluetooth scan failed (code $errorCode)"
                }
            }
        }
        scanCallback = callback

        try {
            scanner.startScan(
                null,
                ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                    .build(),
                callback
            )
            val stopTask = Runnable {
                stopReadOnlyScan()
                isScanning = false
                if (scanStatus.startsWith("Scanning")) {
                    scanStatus = if (foundDevices.isEmpty()) {
                        "Scan finished · no Bluetooth devices detected"
                    } else {
                        "Scan finished · ${foundDevices.size} device entries found"
                    }
                }
            }
            stopScanTask = stopTask
            mainHandler.postDelayed(stopTask, 10_000L)
        } catch (securityException: SecurityException) {
            isScanning = false
            scanStatus = "Bluetooth permission is required to scan"
        } catch (exception: Exception) {
            isScanning = false
            scanStatus = "Could not start Bluetooth scan"
        }
    }

    @Suppress("MissingPermission")
    private fun stopReadOnlyScan() {
        stopScanTask?.let(mainHandler::removeCallbacks)
        stopScanTask = null
        val scanner = bleScanner
        val callback = scanCallback
        if (scanner != null && callback != null) {
            try {
                scanner.stopScan(callback)
            } catch (_: SecurityException) {
                // The scan may already have been stopped or permission may have changed.
            } catch (_: Exception) {
                // Keep the app responsive if Android has already stopped the scan.
            }
        }
        scanCallback = null
    }

    override fun onDestroy() {
        stopReadOnlyScan()
        super.onDestroy()
    }
}

@Composable
private fun NamiDashboard(
    scanStatus: String,
    foundDevices: List<String>,
    isScanning: Boolean,
    onScanClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .padding(horizontal = 22.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "NAMI",
                    color = White,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 3.sp
                )
                Text(
                    text = "KLIMA CONNECT",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .border(1.dp, Color(0xFF343741), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Tune, contentDescription = "Settings", tint = White)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF241116), RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Bluetooth, contentDescription = null, tint = Red)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp)
            ) {
                Text("Scooter not connected", color = White, fontWeight = FontWeight.SemiBold)
                Text("Bluetooth scan only · no commands sent", color = Muted, fontSize = 10.sp)
            }
            Text("SCAN", color = Red, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }

        Button(
            onClick = onScanClick,
            enabled = !isScanning,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Red,
                contentColor = White
            )
        ) {
            Icon(Icons.Default.Bluetooth, contentDescription = null)
            Text(if (isScanning) "  Scanning…" else "  Scan for Bluetooth devices", fontWeight = FontWeight.Bold)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Panel, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("BLUETOOTH SCAN", color = White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text(scanStatus, color = Muted, fontSize = 11.sp)
            if (foundDevices.isNotEmpty()) {
                foundDevices.take(8).forEach { device ->
                    Text("•  $device", color = White, fontSize = 12.sp)
                }
                Text(
                    "Nearby devices are not necessarily your NAMI scooter.",
                    color = Muted,
                    fontSize = 10.sp
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF20232B), Panel)),
                    RoundedCornerShape(24.dp)
                )
                .padding(vertical = 22.dp, horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("CURRENT SPEED", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("0", color = White, fontSize = 64.sp, fontWeight = FontWeight.Light)
                Text("km/h", color = Muted, fontSize = 16.sp, modifier = Modifier.padding(bottom = 12.dp, start = 8.dp))
            }
            Text("DEMO DISPLAY · NOT LIVE DATA", color = Red, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(
                modifier = Modifier.weight(1f),
                title = "BATTERY",
                value = "--",
                unit = "not connected",
                icon = Icons.Default.BatteryChargingFull
            )
            MetricCard(
                modifier = Modifier.weight(1f),
                title = "RANGE",
                value = "--",
                unit = "estimate unavailable",
                icon = Icons.Default.Speed
            )
        }

        Text("QUICK ACCESS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickAction(
                modifier = Modifier.weight(1f),
                label = "Ride history",
                icon = Icons.Default.History
            )
            QuickAction(
                modifier = Modifier.weight(1f),
                label = "Navigation",
                icon = Icons.Default.Directions
            )
        }

        Spacer(Modifier.weight(1f))
        Text(
            text = "NAMI KLIMA CONNECT  •  VERSION 0.1.0",
            color = Color(0xFF626773),
            fontSize = 9.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun MetricCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    unit: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Column(
        modifier = modifier
            .background(Panel, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Red, modifier = Modifier.size(21.dp))
        Spacer(Modifier.height(14.dp))
        Text(title, color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text(value, color = White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        Text(unit, color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun QuickAction(
    modifier: Modifier = Modifier,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Button(
        onClick = { },
        modifier = modifier.height(58.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Panel,
            contentColor = White
        )
    ) {
        Icon(icon, contentDescription = null, tint = Red)
        Text(label, modifier = Modifier.padding(start = 8.dp), fontSize = 12.sp)
    }
}
