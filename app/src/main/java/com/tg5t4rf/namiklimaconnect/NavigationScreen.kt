package com.tg5t4rf.namiklimaconnect

import android.location.Geocoder
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.util.Locale

private val NavPanel = Color(0xFF15171D)
private val NavMuted = Color(0xFF9297A3)
private val NavRed = Color(0xFFE32636)
private val NavWhite = Color(0xFFF7F7F8)

@Composable
internal fun NavigationScreen(onNavigate: (AppScreen) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var destination by remember { mutableStateOf("") }
    var destinationLabel by remember { mutableStateOf("No destination selected") }
    var searchMessage by remember { mutableStateOf("Search for a destination to place it on the map.") }
    var searching by remember { mutableStateOf(false) }
    var selectedPoint by remember { mutableStateOf<GeoPoint?>(null) }

    Configuration.getInstance().userAgentValue = context.packageName
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(11.5)
            controller.setCenter(GeoPoint(32.0167, 34.7500))
            setBuiltInZoomControls(false)
        }
    }
    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    fun searchDestination() {
        val query = destination.trim()
        if (query.isBlank()) {
            searchMessage = "Enter a street, place or address first."
            return
        }
        searching = true
        searchMessage = "Searching for destination…"
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    @Suppress("DEPRECATION")
                    Geocoder(context, Locale.getDefault()).getFromLocationName(query, 1)?.firstOrNull()
                } catch (_: Exception) { null }
            }
            searching = false
            if (result != null) {
                val point = GeoPoint(result.latitude, result.longitude)
                selectedPoint = point
                destinationLabel = result.getAddressLine(0) ?: query
                searchMessage = "Destination marked on the map. Review the area before your trip."
                mapView.overlays.removeAll { it is Marker }
                mapView.overlays.add(Marker(mapView).apply {
                    position = point
                    title = destinationLabel
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                })
                mapView.controller.animateTo(point)
                mapView.controller.setZoom(15.0)
                mapView.invalidate()
            } else {
                searchMessage = "Destination not found. Check the spelling or try a nearby landmark."
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("NAVIGATION", color = NavWhite, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
        Text("Scooter trip planning", color = NavMuted, fontSize = 12.sp)
        Column(Modifier.fillMaxWidth().background(NavPanel, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Choose your destination", color = NavWhite, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = destination, onValueChange = { destination = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Street, place or address", color = NavMuted) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { searchDestination() }),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = NavWhite, unfocusedTextColor = NavWhite, focusedBorderColor = NavRed, unfocusedBorderColor = NavMuted, cursorColor = NavRed)
            )
            Button(onClick = { searchDestination() }, enabled = !searching, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = NavRed, contentColor = NavWhite)) {
                if (searching) { CircularProgressIndicator(color = NavWhite, modifier = Modifier.height(18.dp), strokeWidth = 2.dp); Text("  Searching…") }
                else Text("Find destination", fontWeight = FontWeight.Bold)
            }
            Text(searchMessage, color = NavMuted, fontSize = 11.sp)
        }
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxWidth().height(330.dp).background(NavPanel, RoundedCornerShape(18.dp)))
        Text("© OpenStreetMap contributors", color = NavMuted, fontSize = 9.sp)
        Column(Modifier.fillMaxWidth().background(NavPanel, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("TRIP DESTINATION", color = NavMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Text(destinationLabel, color = NavWhite, fontSize = 12.sp)
            if (selectedPoint != null) Text("Destination pin placed", color = NavMuted, fontSize = 10.sp)
        }
        Text("Planning map only. It does not verify scooter-legal roads, surface conditions, hazards or a safe route, and it does not provide turn-by-turn guidance. Set up your destination while stationary.", color = NavMuted, fontSize = 11.sp, lineHeight = 17.sp)
        Button(onClick = { onNavigate(AppScreen.Dashboard) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = NavRed)) { Text("Back to dashboard", color = NavWhite) }
        Spacer(Modifier.height(4.dp))
    }
}