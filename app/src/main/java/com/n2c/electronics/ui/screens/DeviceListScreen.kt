package com.n2c.electronics.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material3.HorizontalDivider
import com.n2c.electronics.BuildConfig
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import com.n2c.electronics.R
import com.n2c.electronics.data.ConnectionState
import com.n2c.electronics.data.WifiNetwork
import com.n2c.electronics.data.WifiScanState
import com.n2c.electronics.ui.components.DeviceCard
import com.n2c.electronics.ui.components.PasswordDialog
import com.n2c.electronics.ui.theme.N2CBorder
import com.n2c.electronics.ui.theme.N2CDark
import com.n2c.electronics.ui.theme.N2CSurfaceVariant
import com.n2c.electronics.ui.theme.N2COrange
import com.n2c.electronics.ui.theme.N2CSurface
import com.n2c.electronics.ui.theme.N2CTextSecondary
import com.n2c.electronics.viewmodel.WifiViewModel

@Composable
fun DeviceListScreen(
    viewModel: WifiViewModel,
    onDeviceConnected: () -> Unit
) {
    val context = LocalContext.current
    val scanState by viewModel.scanState.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    val selectedNetwork by viewModel.selectedNetwork.collectAsState()
    val showPasswordDialog by viewModel.showPasswordDialog.collectAsState()
    val currentConnectedSsid by viewModel.currentConnectedSsid.collectAsState()

    val locationServicesEnabled = remember { viewModel.isLocationServicesEnabled() }

    LaunchedEffect(Unit) {
        if (!viewModel.isWifiEnabled()) {
            // Handled by WifiDisabled state in scan
        } else {
            viewModel.startScan()
        }
    }

    LaunchedEffect(connectionState) {
        if (connectionState is ConnectionState.Connected) {
            onDeviceConnected()
        }
    }

    // Password dialog overlay
    if (showPasswordDialog && selectedNetwork != null) {
        PasswordDialog(
            networkName = selectedNetwork!!.ssid,
            onConfirm = { password -> viewModel.onPasswordEntered(password) },
            onDismiss = { viewModel.onPasswordDismissed() }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(N2CDark)
            .statusBarsPadding()
    ) {
        // Top bar
        DeviceListTopBar(
            onRefresh = { viewModel.startScan() },
            isScanning = scanState is WifiScanState.Scanning
                    || connectionState is ConnectionState.Connecting
                    || connectionState is ConnectionState.AwaitingSystemDialog
        )

        if (BuildConfig.DEBUG) {
            DebugPanel(onInjectMocks = { viewModel.injectMockNetworks() })
        }

        // On Android 9+ SSIDs are hidden unless Location Services (GPS) is ON.
        if (!locationServicesEnabled) {
            LocationServicesWarning(
                onOpenSettings = {
                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                }
            )
        }

        AnimatedContent(
            targetState = scanState,
            transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) },
            label = "scan_state"
        ) { state ->
            when (state) {
                is WifiScanState.Idle -> {
                    ScanPromptContent(onScan = { viewModel.startScan() })
                }
                is WifiScanState.WifiDisabled -> {
                    WifiDisabledContent(
                        onEnable = {
                            viewModel.enableWifi()
                            // On Android 10+ programmatic enable is blocked; open settings as fallback
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                            }
                        }
                    )
                }
                is WifiScanState.Scanning -> {
                    ScanningContent()
                }
                is WifiScanState.Results -> {
                    if (state.networks.isEmpty()) {
                        NoDevicesContent(onRescan = { viewModel.startScan() })
                    } else {
                        DeviceResultsContent(
                            networks = state.networks,
                            connectionState = connectionState,
                            currentConnectedSsid = currentConnectedSsid,
                            onNetworkSelected = { viewModel.onNetworkSelected(it) }
                        )
                    }
                }
                is WifiScanState.Error -> {
                    ErrorContent(
                        message = state.message,
                        onRetry = { viewModel.startScan() }
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceListTopBar(onRefresh: () -> Unit, isScanning: Boolean) {
    val rotation by rememberInfiniteTransition(label = "rotate").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing)),
        label = "rotate_val"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "N2C ELECTRONICS",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = N2COrange,
                    letterSpacing = TextUnit(4f, TextUnitType.Sp),
                    fontWeight = FontWeight.SemiBold
                )
            )
            Text(
                text = stringResource(R.string.available_devices),
                style = MaterialTheme.typography.titleLarge
            )
        }

        IconButton(
            onClick = onRefresh,
            modifier = Modifier
                .background(N2CSurface, CircleShape)
                .size(44.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = stringResource(R.string.scan_again),
                tint = if (isScanning) N2COrange else N2CTextSecondary,
                modifier = if (isScanning) Modifier.rotate(rotation) else Modifier
            )
        }
    }
}

@Composable
private fun ScanPromptContent(onScan: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = N2COrange,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Find Nearby Devices",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Tap the button below to scan for N2C Electronics devices in range.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(40.dp))
        Button(
            onClick = onScan,
            colors = ButtonDefaults.buttonColors(containerColor = N2COrange),
            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 14.dp)
        ) {
            Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = "Scan for Devices", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ScanningContent() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            color = N2COrange,
            strokeWidth = 3.dp,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.scanning),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Looking for N2C- networks nearby…",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun NoDevicesContent(onRescan: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.SignalWifiOff,
            contentDescription = null,
            tint = N2CTextSecondary,
            modifier = Modifier.size(72.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.no_devices_found),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.no_devices_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(40.dp))
        OutlinedButton(
            onClick = onRescan,
            border = BorderStroke(1.dp, N2COrange)
        ) {
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = null,
                tint = N2COrange,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.scan_again), color = N2COrange)
        }
    }
}

@Composable
private fun WifiDisabledContent(onEnable: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.WifiOff,
            contentDescription = null,
            tint = N2COrange,
            modifier = Modifier.size(72.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.wifi_disabled),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.wifi_disabled_message),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(40.dp))
        Button(
            onClick = onEnable,
            colors = ButtonDefaults.buttonColors(containerColor = N2COrange)
        ) {
            Text(stringResource(R.string.enable_wifi))
        }
    }
}

@Composable
private fun DeviceResultsContent(
    networks: List<WifiNetwork>,
    connectionState: ConnectionState,
    currentConnectedSsid: String?,
    onNetworkSelected: (WifiNetwork) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = "${networks.size} device${if (networks.size != 1) "s" else ""} found",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }

        // Android 10+ shows its own system panel for Wi-Fi connection confirmation.
        if (connectionState is ConnectionState.AwaitingSystemDialog) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(N2CSurfaceVariant, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = N2COrange
                    )
                    Column {
                        Text(
                            "Confirm in Android's dialog",
                            style = MaterialTheme.typography.labelMedium,
                            color = N2COrange
                        )
                        Text(
                            "A system panel has appeared — select \"${(connectionState as ConnectionState.AwaitingSystemDialog).ssid}\" there to continue.",
                            style = MaterialTheme.typography.bodySmall,
                            color = N2CTextSecondary
                        )
                    }
                }
            }
        }

        items(networks, key = { it.bssid }) { network ->
            DeviceCard(
                network = network,
                connectionState = connectionState,
                isSystemConnected = currentConnectedSsid == network.ssid,
                onClick = { onNetworkSelected(network) }
            )
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun LocationServicesWarning(onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(N2CSurfaceVariant)
            .clickable { onOpenSettings() }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            Icons.Rounded.LocationOff,
            contentDescription = null,
            tint = N2COrange,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Location Services off",
                style = MaterialTheme.typography.labelMedium,
                color = N2COrange
            )
            Text(
                "Android hides Wi-Fi names without it. Tap to enable.",
                style = MaterialTheme.typography.bodySmall,
                color = N2CTextSecondary
            )
        }
    }
}

@Composable
private fun DebugPanel(onInjectMocks: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(N2CSurfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.BugReport,
                contentDescription = null,
                tint = N2COrange,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "DEBUG",
                style = MaterialTheme.typography.labelSmall.copy(color = N2COrange)
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = if (expanded) "▲" else "▼",
                style = MaterialTheme.typography.labelSmall,
                color = N2CTextSecondary
            )
        }

        if (expanded) {
            HorizontalDivider(color = N2CBorder, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onInjectMocks,
                    border = BorderStroke(1.dp, N2COrange),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("Inject 4 Mock Devices", color = N2COrange,
                        style = MaterialTheme.typography.labelSmall)
                }
            }
            Text(
                text = "Mock connections navigate to http://10.0.2.2:8080\n" +
                        "Run: python3 -m http.server 8080",
                style = MaterialTheme.typography.labelSmall,
                color = N2CTextSecondary,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp)
            )
        }
        HorizontalDivider(color = N2CBorder, thickness = 1.dp)
    }
}

@Composable
private fun ErrorContent(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.WifiOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Scan Error",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = N2CTextSecondary
        )
        Spacer(modifier = Modifier.height(40.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = N2COrange)
        ) {
            Text(stringResource(R.string.try_again))
        }
    }
}
