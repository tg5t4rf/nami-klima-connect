package com.tg5t4rf.namiklimaconnect

import android.Manifest
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Background = Color(0xFF08090C)
private val Panel = Color(0xFF15171D)
private val Muted = Color(0xFF9297A3)
private val Red = Color(0xFFE32636)
private val White = Color(0xFFF7F7F8)

private enum class AppScreen { Dashboard, History, Navigation, Settings, Scooter }

class MainActivity : ComponentActivity() {
    private lateinit var permissionLauncher: ActivityResultLauncher<Array<String>>
    private var bleScanner: BluetoothLeScanner? = null
    private var scanCallback: ScanCallback? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var stopScanTask: Runnable? = null
    private val foundDevices = mutableStateListOf<String>()
    private val deviceAddresses = mutableStateListOf<String>()
    private val gattServices = mutableStateListOf<String>()
    private var gattStatus by mutableStateOf("Not connected")
    private var bleInspector: ReadOnlyBleInspector? = null
    private val devicePositions = mutableMapOf<String, Int>()
    private var isScanning by mutableStateOf(false)
    private var scanStatus by mutableStateOf("Ready to scan nearby Bluetooth devices")
    private var currentScreen by mutableStateOf(AppScreen.Dashboard)
    private var useMph by mutableStateOf(false)
    private val preferences by lazy { getSharedPreferences("nami_settings", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useMph = preferences.getBoolean("use_mph", false)
        permissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { results ->
            if (results.isNotEmpty() && results.values.all { it }) startReadOnlyScan()
            else {
                isScanning = false
                scanStatus = "Bluetooth scan permission was not granted"
            }
        }
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = Background) {
                    NamiApp(
                        screen = currentScreen,
                        onNavigate = { currentScreen = it },
                        scanStatus = scanStatus,
                        foundDevices = foundDevices,
                        deviceAddresses = deviceAddresses,
                        onDeviceSelected = { connectToSelectedDevice(it) },
                        gattStatus = gattStatus,
                        gattServices = gattServices,
                        isScanning = isScanning,
                        onScanClick = { requestScanPermissionAndStart() },
                        useMph = useMph,
                        onUnitChange = { useMph = it; preferences.edit().putBoolean("use_mph", it).apply() },
                        onOpenMaps = { openMaps() }
                    )
                }
            }
        }
    }

    private fun openMaps() {
        val uri = Uri.parse("https://www.google.com/maps/dir/?api=1")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        if (intent.resolveActivity(packageManager) != null) startActivity(intent)
    }

    private fun connectToSelectedDevice(address: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            scanStatus = "Bluetooth connect permission is required. Scan again and allow it."
            return
        }
        val device = try {
            getSystemService(BluetoothManager::class.java)?.adapter?.getRemoteDevice(address)
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: SecurityException) {
            null
        }
        if (device == null) {
            gattStatus = "Could not select this device. Scan again."
            return
        }
        if (isScanning) stopReadOnlyScan()
        bleInspector?.close()
        gattServices.clear()
        gattStatus = "Connecting to selected device…"
        bleInspector = ReadOnlyBleInspector(
            context = this,
            onStatus = { value -> runOnUiThread { gattStatus = value } },
            onServices = { values -> runOnUiThread { gattServices.clear(); gattServices.addAll(values) } }
        ).also { inspector -> inspector.connect(device) }
    }

    private fun requestScanPermissionAndStart() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        val missing = permissions.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) startReadOnlyScan()
        else permissionLauncher.launch(missing.toTypedArray())
    }

    @Suppress("MissingPermission")
    private fun startReadOnlyScan() {
        stopReadOnlyScan()
        foundDevices.clear()
        deviceAddresses.clear()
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
                val key = result.device.address
                val name = result.scanRecord?.deviceName ?: "Unnamed Bluetooth device"
                val item = "$name · ${result.rssi} dBm · ${bluetoothSignalLabel(result.rssi)}"
                runOnUiThread {
                    val position = devicePositions[key]
                    if (position == null) {
                        devicePositions[key] = foundDevices.size
                        deviceAddresses.add(key)
                        foundDevices.add(item)
                    } else if (position < foundDevices.size) foundDevices[position] = item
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
                ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build(),
                callback
            )
            val task = Runnable {
                stopReadOnlyScan()
                isScanning = false
                if (scanStatus.startsWith("Scanning")) {
                    scanStatus = if (foundDevices.isEmpty())
                        "Scan finished · no Bluetooth devices detected"
                    else "Scan finished · ${foundDevices.size} device entries found"
                }
            }
            stopScanTask = task
            mainHandler.postDelayed(task, 10_000L)
        } catch (_: SecurityException) {
            isScanning = false
            scanStatus = "Bluetooth permission is required to scan"
        } catch (_: Exception) {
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
            try { scanner.stopScan(callback) } catch (_: Exception) { }
        }
        scanCallback = null
    }

    override fun onStop() {
        bleInspector?.close()
        bleInspector = null
        gattServices.clear()
        if (gattStatus.startsWith("Connected") || gattStatus.startsWith("Connecting")) {
            gattStatus = "Disconnected · app moved to background"
        }
        if (isScanning) {
            stopReadOnlyScan()
            isScanning = false
            scanStatus = "Scan paused because the app is in the background"
        }
        super.onStop()
    }

    override fun onDestroy() {
        stopReadOnlyScan()
        bleInspector?.close()
        bleInspector = null
        super.onDestroy()
    }
}

@Composable
private fun NamiApp(
    screen: AppScreen,
    onNavigate: (AppScreen) -> Unit,
    scanStatus: String,
    foundDevices: List<String>,
    deviceAddresses: List<String>,
    onDeviceSelected: (String) -> Unit,
    gattStatus: String,
    gattServices: List<String>,
    isScanning: Boolean,
    onScanClick: () -> Unit,
    useMph: Boolean,
    onUnitChange: (Boolean) -> Unit,
    onOpenMaps: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(Background).padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("NAMI", color = White, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Text("KLIMA CONNECT", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            }
            Text("V ${BuildConfig.VERSION_NAME}", color = Muted, fontSize = 10.sp)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            when (screen) {
                AppScreen.Dashboard -> DashboardScreen(scanStatus, foundDevices, deviceAddresses, onDeviceSelected, gattStatus, gattServices, isScanning, onScanClick, useMph, onNavigate)
                AppScreen.History -> HistoryScreen(onNavigate)
                AppScreen.Navigation -> NavigationScreen(onNavigate, onOpenMaps)
                AppScreen.Settings -> SettingsScreen(useMph, onUnitChange, onNavigate)
                AppScreen.Scooter -> ScooterScreen(scanStatus, onNavigate, onScanClick, isScanning, gattStatus, gattServices)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NavButton("Home", Icons.Default.Home, screen == AppScreen.Dashboard, Modifier.weight(1f)) { onNavigate(AppScreen.Dashboard) }
            NavButton("History", Icons.Default.History, screen == AppScreen.History, Modifier.weight(1f)) { onNavigate(AppScreen.History) }
            NavButton("Navigate", Icons.Default.Directions, screen == AppScreen.Navigation, Modifier.weight(1f)) { onNavigate(AppScreen.Navigation) }
            NavButton("Scooter", Icons.Default.Bluetooth, screen == AppScreen.Scooter, Modifier.weight(1f)) { onNavigate(AppScreen.Scooter) }
            NavButton("Settings", Icons.Default.Tune, screen == AppScreen.Settings, Modifier.weight(1f)) { onNavigate(AppScreen.Settings) }
        }
    }
}

@Composable
private fun DashboardScreen(
    scanStatus: String, foundDevices: List<String>, deviceAddresses: List<String>,
    onDeviceSelected: (String) -> Unit, gattStatus: String, gattServices: List<String>,
    isScanning: Boolean, onScanClick: () -> Unit,
    useMph: Boolean, onNavigate: (AppScreen) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("YOUR RIDE", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Row(Modifier.fillMaxWidth().background(Color(0xFF241116), RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Bluetooth, null, tint = Red)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(
                    if (gattStatus.startsWith("Connected")) "Bluetooth device connected" else "Scooter not connected",
                    color = White,
                    fontWeight = FontWeight.SemiBold
                )
                Text("Read-only Bluetooth discovery", color = Muted, fontSize = 10.sp)
            }
            Text(
                if (gattStatus.startsWith("Connected")) "CONNECTED" else "OFFLINE",
                color = if (gattStatus.startsWith("Connected")) Color(0xFF55C98A) else Red,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Button(onClick = onScanClick, enabled = !isScanning, modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = Red, contentColor = White)) {
            Icon(Icons.Default.Bluetooth, null)
            Text(if (isScanning) "  Scanning…" else "  Scan for scooter", fontWeight = FontWeight.Bold)
        }
        Text(scanStatus, color = Muted, fontSize = 11.sp)
        foundDevices.take(8).forEachIndexed { index, item ->
            val address = deviceAddresses.getOrNull(index)
            Text(
                "•  $item · tap to inspect",
                color = White,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().clickable(enabled = address != null) {
                    address?.let(onDeviceSelected)
                }.padding(vertical = 5.dp)
            )
        }
        if (foundDevices.isNotEmpty()) Text("Select a device to inspect its Bluetooth services. Nearby devices are not automatically confirmed as your scooter.", color = Muted, fontSize = 10.sp)
        InfoPanel("Bluetooth connection", gattStatus)
        gattServices.take(12).forEach { Text(it, color = Muted, fontSize = 10.sp) }
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF20232B), Panel)), RoundedCornerShape(22.dp)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("CURRENT SPEED", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
            Text("--", color = White, fontSize = 62.sp, fontWeight = FontWeight.Light)
            Text(if (useMph) "mph" else "km/h", color = Muted, fontSize = 14.sp)
            Text("WAITING FOR VERIFIED LIVE DATA", color = Red, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard(Modifier.weight(1f), "BATTERY", "--", "Not connected", Icons.Default.BatteryChargingFull)
            MetricCard(Modifier.weight(1f), "RANGE", "--", "Not available", Icons.Default.Speed)
        }
        Text("QUICK ACCESS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onNavigate(AppScreen.History) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Panel)) { Icon(Icons.Default.History, null, tint = Red); Text(" History", color = White) }
            Button(onClick = { onNavigate(AppScreen.Navigation) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Panel)) { Icon(Icons.Default.Directions, null, tint = Red); Text(" Map", color = White) }
        }
        Button(onClick = { onNavigate(AppScreen.Settings) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Panel)) {
            Icon(Icons.Default.Tune, null, tint = Red); Text(" App settings", color = White)
        }
    }
}

@Composable
private fun HistoryScreen(onNavigate: (AppScreen) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenTitle("RIDE HISTORY", "Your previous rides will appear here.")
        InfoPanel("No rides recorded yet", "Ride history will become available after the app can reliably read real ride data from the scooter. We will not invent distance, speed or trip records.")
        Button(onClick = { onNavigate(AppScreen.Dashboard) }, colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("Back to dashboard") }
    }
}

@Composable
private fun NavigationScreen(onNavigate: (AppScreen) -> Unit, onOpenMaps: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenTitle("NAVIGATION", "Route planning")
        InfoPanel("Navigation setup", "Google Maps opens as a separate app. Enter your destination there. This app does not yet provide live scooter maps, GPS tracking or turn-by-turn directions.")
        Text("Set your destination before starting to ride. Do not use the phone while moving.", color = Muted, fontSize = 12.sp)
        Button(onClick = onOpenMaps, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Red)) { Icon(Icons.Default.Directions, null); Text(" Open Google Maps") }
        Button(onClick = { onNavigate(AppScreen.Dashboard) }, colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("Back to dashboard") }
    }
}

@Composable
private fun SettingsScreen(
    useMph: Boolean, onUnitChange: (Boolean) -> Unit,
    onNavigate: (AppScreen) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenTitle("SETTINGS", "Customize the app")
        Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Speed unit", color = White, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (useMph) "Miles per hour (mph)" else "Kilometers per hour (km/h)", color = Muted, fontSize = 12.sp)
                Switch(checked = useMph, onCheckedChange = onUnitChange)
            }
        }
        InfoPanel("Notifications", "Ride alerts are not implemented yet. This section will be enabled only when real notification features are available.")
        InfoPanel("App information", "NAMI KLIMA CONNECT · Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
        InfoPanel("Scooter settings", "Only verified, safe information will be shown here. Motor, brake, speed-limit and riding-control commands are not available in this app.")
        Button(onClick = { onNavigate(AppScreen.Dashboard) }, colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("Save and return") }
    }
}

@Composable
private fun ScooterScreen(scanStatus: String, onNavigate: (AppScreen) -> Unit, onScanClick: () -> Unit, isScanning: Boolean, gattStatus: String, gattServices: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenTitle("MY NAMI KLIMA", "Scooter connection and status")
        InfoPanel("Scan status", scanStatus)
        InfoPanel("Bluetooth connection", gattStatus)
        gattServices.take(20).forEach { Text(it, color = Muted, fontSize = 10.sp) }
        Button(onClick = onScanClick, enabled = !isScanning, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Red)) {
            Icon(Icons.Default.Bluetooth, null); Text(if (isScanning) "Scanning…" else "Scan for Bluetooth devices")
        }
        InfoPanel("Scooter controls", "This screen is for safe status information. It will not send throttle, brake, motor or speed-limit commands.")
        InfoPanel("Next development step", "Identify the scooter's Bluetooth service and verify which read-only data fields are supported.")
        OutlinedButton(onClick = { onNavigate(AppScreen.Settings) }, modifier = Modifier.fillMaxWidth()) { Text("Open app settings", color = White) }
    }
}

@Composable
private fun ScreenTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Text(subtitle, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun InfoPanel(title: String, body: String) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(title, color = White, fontWeight = FontWeight.SemiBold)
        Text(body, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun NavButton(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.height(48.dp), shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (selected) Color(0xFF32141A) else Panel, contentColor = if (selected) Red else Muted),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 4.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(17.dp))
            Text(label, fontSize = 8.sp, maxLines = 1)
        }
    }
}

@Composable
private fun MetricCard(modifier: Modifier, title: String, value: String, unit: String, icon: ImageVector) {
    Column(modifier.background(Panel, RoundedCornerShape(16.dp)).padding(14.dp)) {
        Icon(icon, null, tint = Red, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(10.dp))
        Text(title, color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(value, color = White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        Text(unit, color = Muted, fontSize = 10.sp)
    }
}

internal fun bluetoothSignalLabel(rssi: Int): String = when {
    rssi >= -60 -> "Strong signal"
    rssi >= -75 -> "Medium signal"
    rssi >= -90 -> "Weak signal"
    else -> "Very weak signal"
}
