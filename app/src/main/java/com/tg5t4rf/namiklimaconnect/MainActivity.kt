package com.tg5t4rf.namiklimaconnect

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Background
                ) {
                    NamiDashboard()
                }
            }
        }
    }
}

@Composable
private fun NamiDashboard() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .padding(horizontal = 22.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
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
                Text("Bluetooth connection is not active", color = Muted, fontSize = 11.sp)
            }
            Text("OFFLINE", color = Red, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF20232B), Panel)),
                    RoundedCornerShape(24.dp)
                )
                .padding(vertical = 26.dp, horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("CURRENT SPEED", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("0", color = White, fontSize = 76.sp, fontWeight = FontWeight.Light)
                Text("km/h", color = Muted, fontSize = 16.sp, modifier = Modifier.padding(bottom = 14.dp, start = 8.dp))
            }
            Text("DEMO DISPLAY · NOT LIVE DATA", color = Red, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(Color(0xFF343741), CircleShape)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.04f)
                        .height(5.dp)
                        .background(Red, CircleShape)
                )
            }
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
