package com.n2c.electronics.wifi

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.ScanResult
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.util.Log
import com.n2c.electronics.data.ConnectionState
import com.n2c.electronics.data.WifiNetwork
import com.n2c.electronics.data.WifiScanState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "N2CWifiManager"
private const val N2C_PREFIX = "N2C-"
private const val DEVICE_IP = "192.168.4.1"
private const val CONNECTION_TIMEOUT_MS = 30_000L

class N2CWifiManager(private val context: Context) {

    private val wifiManager: WifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private val connectivityManager: ConnectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _scanState = MutableStateFlow<WifiScanState>(WifiScanState.Idle)
    val scanState: StateFlow<WifiScanState> = _scanState.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _currentConnectedSsid = MutableStateFlow<String?>(null)
    val currentConnectedSsid: StateFlow<String?> = _currentConnectedSsid.asStateFlow()

    private var activeNetwork: Network? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var scanReceiver: BroadcastReceiver? = null
    private val scope = CoroutineScope(Dispatchers.IO + Job())

    val deviceIpAddress: String get() = DEVICE_IP

    fun isWifiEnabled(): Boolean = wifiManager.isWifiEnabled

    /**
     * Reads the SSID of the Wi-Fi network the OS is currently connected to.
     * WifiManager.connectionInfo works on API 26–34 (deprecated 31+ but not removed).
     * ConnectivityManager.getNetworkCapabilities returns a redacted SSID on API 31+
     * unless a NetworkCallback with FLAG_INCLUDE_LOCATION_INFO was used — so we
     * prefer connectionInfo which honours our ACCESS_FINE_LOCATION grant directly.
     */
    @SuppressLint("MissingPermission")
    fun refreshCurrentConnectedSsid() {
        val ssid: String? = try {
            @Suppress("DEPRECATION")
            wifiManager.connectionInfo?.ssid
                ?.removeSurrounding("\"")
                ?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
        } catch (e: SecurityException) {
            Log.w(TAG, "No permission to read connected SSID: ${e.message}")
            null
        }
        Log.d(TAG, "refreshCurrentConnectedSsid → $ssid")
        _currentConnectedSsid.value = ssid
    }

    fun startScan() {
        if (!wifiManager.isWifiEnabled) {
            _scanState.value = WifiScanState.WifiDisabled
            return
        }
        refreshCurrentConnectedSsid()
        _scanState.value = WifiScanState.Scanning

        // Show whatever is cached immediately so the list is never blank while
        // waiting for the broadcast — especially useful when throttled.
        processScanResults(isCacheOnly = true)

        registerScanReceiver()

        @Suppress("DEPRECATION")
        val success = wifiManager.startScan()
        if (!success) {
            // OS throttled the scan (Android 9+ limit: 4 scans per 2 min).
            // processScanResults already ran above with cached data; just update
            // the scan state so the UI stops showing the "Scanning…" spinner.
            Log.w(TAG, "startScan() throttled — showing cached results")
            processScanResults()
        }
    }

    private fun registerScanReceiver() {
        scanReceiver?.let {
            try { context.unregisterReceiver(it) } catch (e: Exception) { Log.w(TAG, "unregister scan receiver: ${e.message}") }
        }
        scanReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) {
                    processScanResults()
                }
            }
        }
        context.registerReceiver(
            scanReceiver,
            IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        )
    }

    @SuppressLint("MissingPermission")
    private fun processScanResults(isCacheOnly: Boolean = false) {
        val results: List<ScanResult> = try {
            wifiManager.scanResults ?: emptyList()
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission denied for scan results", e)
            _scanState.value = WifiScanState.Error("Location permission is required to scan for Wi-Fi networks.")
            return
        }

        Log.d(TAG, "processScanResults: ${results.size} raw results (cacheOnly=$isCacheOnly)")

        val networks = results
            .filter { it.SSID.isNotBlank() } // show all networks (testing mode)
            .distinctBy { it.SSID }
            .sortedByDescending { it.level }
            .map { result ->
                Log.d(TAG, "  found SSID=${result.SSID}  RSSI=${result.level}  caps=${result.capabilities}")
                WifiNetwork(
                    ssid = result.SSID,
                    bssid = result.BSSID,
                    rssi = result.level,
                    isSecured = result.capabilities.contains("WPA") ||
                            result.capabilities.contains("WEP") ||
                            result.capabilities.contains("PSK"),
                    capabilities = result.capabilities
                )
            }

        // During cache-only pass keep the Scanning state visible; a fresh
        // broadcast will update to Results shortly after.
        if (isCacheOnly) {
            if (networks.isNotEmpty()) {
                Log.d(TAG, "Showing ${networks.size} cached networks while fresh scan runs")
                _scanState.value = WifiScanState.Results(networks)
            }
            return
        }

        _scanState.value = WifiScanState.Results(networks)
    }

    fun connectToNetwork(network: WifiNetwork, password: String?) {
        _connectionState.value = ConnectionState.Connecting(network.ssid)
        scope.launch {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    connectApi29Plus(network, password)
                } else {
                    connectLegacy(network, password)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Connection error", e)
                _connectionState.value = ConnectionState.Failed(
                    network.ssid,
                    e.message ?: "Unknown error"
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectApi29Plus(network: WifiNetwork, password: String?) {
        // Unregister any previous callback but keep activeNetwork until we know
        // the new connection succeeded or failed.
        networkCallback?.let {
            try { connectivityManager.unregisterNetworkCallback(it) } catch (e: Exception) { /* ignore */ }
            networkCallback = null
        }

        val specifierBuilder = WifiNetworkSpecifier.Builder()
            .setSsid(network.ssid)

        if (network.isSecured && !password.isNullOrBlank()) {
            when {
                network.isWpa3 -> {
                    Log.d(TAG, "Using WPA3 passphrase for ${network.ssid}")
                    specifierBuilder.setWpa3Passphrase(password)
                }
                else -> {
                    Log.d(TAG, "Using WPA2 passphrase for ${network.ssid}")
                    specifierBuilder.setWpa2Passphrase(password)
                }
            }
        }

        val networkRequest = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specifierBuilder.build())
            .build()

        // Signal UI to show "Confirm in the Android dialog" hint
        _connectionState.value = ConnectionState.AwaitingSystemDialog(network.ssid)

        // Use a plain CompletableDeferred instead of callbackFlow so that the
        // callback is NOT unregistered when we get the first result.
        // The callback must stay alive to receive future onLost events.
        val result = kotlinx.coroutines.CompletableDeferred<Boolean>()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(net: Network) {
                Log.d(TAG, "onAvailable: $net for ${network.ssid}")
                activeNetwork = net
                result.complete(true)
            }
            override fun onUnavailable() {
                Log.w(TAG, "onUnavailable for ${network.ssid} — wrong password or dialog dismissed")
                result.complete(false)
            }
            override fun onLost(net: Network) {
                Log.d(TAG, "onLost: $net for ${network.ssid}")
                if (net == activeNetwork) {
                    activeNetwork = null
                    networkCallback = null
                    _connectionState.value = ConnectionState.Disconnected
                }
            }
        }
        networkCallback = callback
        connectivityManager.requestNetwork(networkRequest, callback)

        val connected = withTimeoutOrNull(CONNECTION_TIMEOUT_MS) { result.await() }

        if (connected == true) {
            _connectionState.value = ConnectionState.Connected(network.ssid)
            // callback intentionally kept registered to detect onLost
        } else {
            // Clean up callback since we won't be using this connection
            networkCallback?.let {
                try { connectivityManager.unregisterNetworkCallback(it) } catch (e: Exception) { /* ignore */ }
                networkCallback = null
            }
            activeNetwork = null
            _connectionState.value = ConnectionState.Failed(
                network.ssid,
                if (connected == false)
                    "Connection refused — wrong password, or the Android dialog was dismissed."
                else
                    "Connection timed out. Make sure you confirmed the network in the Android dialog."
            )
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private suspend fun connectLegacy(network: WifiNetwork, password: String?) {
        val config = WifiConfiguration().apply {
            SSID = "\"${network.ssid}\""
            if (network.isSecured && !password.isNullOrBlank()) {
                preSharedKey = "\"$password\""
                allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
            } else {
                allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
            }
        }

        val existingNetworkId = wifiManager.configuredNetworks
            ?.firstOrNull { it.SSID == config.SSID }?.networkId ?: -1

        val networkId = if (existingNetworkId != -1) {
            wifiManager.updateNetwork(config).takeIf { it != -1 } ?: existingNetworkId
        } else {
            wifiManager.addNetwork(config)
        }

        if (networkId == -1) {
            _connectionState.value = ConnectionState.Failed(
                network.ssid,
                "Failed to configure network."
            )
            return
        }

        wifiManager.disconnect()
        wifiManager.enableNetwork(networkId, true)
        wifiManager.reconnect()

        // Poll for connection state
        var attempts = 0
        while (attempts < 30) {
            delay(1000L)
            val info = wifiManager.connectionInfo
            if (info?.ssid == "\"${network.ssid}\"") {
                activeNetwork = null
                _connectionState.value = ConnectionState.Connected(network.ssid)
                return
            }
            attempts++
        }

        _connectionState.value = ConnectionState.Failed(
            network.ssid,
            "Connection timed out."
        )
    }

    fun disconnect() {
        releaseNetworkCallback()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            wifiManager.disconnect()
        }
        _connectionState.value = ConnectionState.Disconnected
        _scanState.value = WifiScanState.Idle
    }

    private fun releaseNetworkCallback() {
        networkCallback?.let {
            try {
                connectivityManager.unregisterNetworkCallback(it)
            } catch (e: Exception) {
                Log.w(TAG, "unregister network callback: ${e.message}")
            }
            networkCallback = null
        }
        activeNetwork = null
    }

    fun cleanup() {
        releaseNetworkCallback()
        scanReceiver?.let {
            try { context.unregisterReceiver(it) } catch (e: Exception) { Log.w(TAG, "cleanup scan receiver: ${e.message}") }
            scanReceiver = null
        }
    }

    /**
     * Bind the process socket to the device's local network so WebView can
     * reach 192.168.4.1 even when the OS considers it to have no internet.
     */
    fun bindProcessToDeviceNetwork(): Boolean {
        return if (activeNetwork != null) {
            connectivityManager.bindProcessToNetwork(activeNetwork)
        } else {
            false
        }
    }

    fun unbindProcessFromNetwork() {
        connectivityManager.bindProcessToNetwork(null)
    }

    // -------------------------------------------------------------------------
    // Debug / testing helpers — called only from debug builds
    // -------------------------------------------------------------------------

    fun injectMockScanResults(networks: List<WifiNetwork>) {
        _scanState.value = WifiScanState.Results(networks)
    }

    fun simulateMockConnection(network: WifiNetwork) {
        _connectionState.value = ConnectionState.Connecting(network.ssid)
        scope.launch {
            delay(1200L) // mimic realistic connection delay
            _connectionState.value = ConnectionState.Connected(network.ssid)
        }
    }
}
