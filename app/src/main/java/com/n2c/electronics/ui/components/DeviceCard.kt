package com.n2c.electronics.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.n2c.electronics.data.ConnectionState
import com.n2c.electronics.data.WifiNetwork
import com.n2c.electronics.ui.theme.N2CBorder
import com.n2c.electronics.ui.theme.N2COrange
import com.n2c.electronics.ui.theme.N2CSurface
import com.n2c.electronics.ui.theme.N2CSurfaceVariant
import com.n2c.electronics.ui.theme.N2CSuccess
import com.n2c.electronics.ui.theme.N2CTextSecondary
import com.n2c.electronics.ui.theme.SignalExcellent
import com.n2c.electronics.ui.theme.SignalFair
import com.n2c.electronics.ui.theme.SignalGood
import com.n2c.electronics.ui.theme.SignalWeak

@Composable
fun DeviceCard(
    network: WifiNetwork,
    connectionState: ConnectionState,
    isSystemConnected: Boolean = false,
    onClick: () -> Unit
) {
    val isConnecting = (connectionState is ConnectionState.Connecting &&
            (connectionState as ConnectionState.Connecting).ssid == network.ssid) ||
            (connectionState is ConnectionState.AwaitingSystemDialog &&
            (connectionState as ConnectionState.AwaitingSystemDialog).ssid == network.ssid)
    val isConnected = connectionState is ConnectionState.Connected &&
            (connectionState as ConnectionState.Connected).ssid == network.ssid
    val isFailed = connectionState is ConnectionState.Failed &&
            (connectionState as ConnectionState.Failed).ssid == network.ssid

    val borderColor by animateColorAsState(
        targetValue = when {
            isConnected -> N2CSuccess
            isConnecting -> N2COrange
            isFailed -> MaterialTheme.colorScheme.error
            isSystemConnected -> N2CSuccess.copy(alpha = 0.6f)
            else -> N2CBorder
        },
        animationSpec = tween(300),
        label = "border_color"
    )

    val bgColor by animateColorAsState(
        targetValue = when {
            isConnected -> Color(0xFF0D2D1A)
            isConnecting -> Color(0xFF1F1200)
            isFailed -> Color(0xFF2D0D0D)
            isSystemConnected -> Color(0xFF0A2010)
            else -> N2CSurface
        },
        animationSpec = tween(300),
        label = "bg_color"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(enabled = !isConnecting && !isConnected) { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Signal icon
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(N2CSurfaceVariant, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Wifi,
                contentDescription = null,
                tint = signalColor(network.signalLevel),
                modifier = Modifier.size(24.dp)
            )
        }

        // Device info
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = network.ssid,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp)
            ) {
                // Security badge
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (network.isSecured) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = N2CTextSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = if (network.isSecured) "Secured" else "Open",
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                Text("·", style = MaterialTheme.typography.labelSmall, color = N2CTextSecondary)

                Text(
                    text = "${network.signalDescription} (${network.rssi} dBm)",
                    style = MaterialTheme.typography.labelSmall
                )
            }

            // System-connected badge (device's active Wi-Fi)
            if (isSystemConnected && !isConnected) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Rounded.Link,
                        contentDescription = null,
                        tint = N2CSuccess.copy(alpha = 0.8f),
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = "Currently connected",
                        style = MaterialTheme.typography.labelSmall,
                        color = N2CSuccess.copy(alpha = 0.8f)
                    )
                }
            }

            // Connection status text (app-initiated)
            if (isConnecting || isConnected || isFailed) {
                Text(
                    text = when {
                        isConnecting -> "Connecting…"
                        isConnected -> "Connected"
                        isFailed -> "Connection failed — tap to retry"
                        else -> ""
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = when {
                            isConnected -> N2CSuccess
                            isConnecting -> N2COrange
                            else -> MaterialTheme.colorScheme.error
                        }
                    ),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // Right-side status indicator
        when {
            isConnecting -> CircularProgressIndicator(
                color = N2COrange,
                strokeWidth = 2.dp,
                modifier = Modifier.size(24.dp)
            )
            isConnected -> Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = "Connected",
                tint = N2CSuccess,
                modifier = Modifier.size(24.dp)
            )
            else -> Unit
        }
    }
}

private fun signalColor(level: Int): Color = when (level) {
    4 -> SignalExcellent
    3 -> SignalGood
    2 -> SignalFair
    else -> SignalWeak
}
