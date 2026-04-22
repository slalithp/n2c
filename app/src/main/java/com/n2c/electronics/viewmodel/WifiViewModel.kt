package com.n2c.electronics.viewmodel

import android.app.Application
import android.content.Context
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.n2c.electronics.BuildConfig
import com.n2c.electronics.data.ConnectionState
import com.n2c.electronics.data.WifiNetwork
import com.n2c.electronics.data.WifiScanState
import com.n2c.electronics.wifi.N2CWifiManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class WifiViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        // Emulator host machine localhost — run: python3 -m http.server 8080
        private const val MOCK_DEVICE_URL = "http://10.0.2.2:8080/"
        // Override URL used when testing real Wi-Fi on a non-N2C network.
        // Set to "" to fall back to the default device IP (192.168.4.1).
        private const val TEST_WIFI_URL = "http://google.com/"
    }

    private val wifiManager = N2CWifiManager(application.applicationContext)

    val scanState: StateFlow<WifiScanState> = wifiManager.scanState
    val connectionState: StateFlow<ConnectionState> = wifiManager.connectionState
    val currentConnectedSsid: StateFlow<String?> = wifiManager.currentConnectedSsid

    private val _selectedNetwork = MutableStateFlow<WifiNetwork?>(null)
    val selectedNetwork: StateFlow<WifiNetwork?> = _selectedNetwork.asStateFlow()

    private val _showPasswordDialog = MutableStateFlow(false)
    val showPasswordDialog: StateFlow<Boolean> = _showPasswordDialog.asStateFlow()

    // In debug builds with mock mode active, point WebView at emulator host so
    // you can serve a test page with: python3 -m http.server 8080
    private var isMockMode = false

    val deviceUrl: String
        get() = when {
            BuildConfig.DEBUG && isMockMode -> MOCK_DEVICE_URL
            BuildConfig.DEBUG && TEST_WIFI_URL.isNotBlank() -> TEST_WIFI_URL
            else -> "http://${wifiManager.deviceIpAddress}/"
        }

    init {
        wifiManager.refreshCurrentConnectedSsid()

        // When connected, bind the process to the device network
        connectionState.onEach { state ->
            when (state) {
                is ConnectionState.Connected -> {
                    wifiManager.bindProcessToDeviceNetwork()
                    wifiManager.refreshCurrentConnectedSsid()
                }
                is ConnectionState.Disconnected -> {
                    wifiManager.unbindProcessFromNetwork()
                    wifiManager.refreshCurrentConnectedSsid()
                }
                else -> Unit
            }
        }.launchIn(viewModelScope)
    }

    fun isWifiEnabled(): Boolean = wifiManager.isWifiEnabled()

    /**
     * Returns true only on API 29+ where location services must also be ON
     * (not just permission granted) for Wi-Fi SSIDs to be returned by the OS.
     */
    fun isLocationServicesEnabled(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return true // not required below API 28
        val lm = getApplication<Application>()
            .getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return LocationManagerCompat.isLocationEnabled(lm)
    }

    fun startScan() {
        wifiManager.startScan()
    }

    fun onNetworkSelected(network: WifiNetwork) {
        _selectedNetwork.value = network
        if (BuildConfig.DEBUG && isMockMode) {
            // In mock mode, secured networks still show the password dialog for UI testing,
            // but the connection is always simulated successfully.
            if (network.isSecured) {
                _showPasswordDialog.value = true
            } else {
                wifiManager.simulateMockConnection(network)
            }
            return
        }
        if (network.isSecured) {
            _showPasswordDialog.value = true
        } else {
            connectToNetwork(network, null)
        }
    }

    fun onPasswordEntered(password: String) {
        _showPasswordDialog.value = false
        val network = _selectedNetwork.value ?: return
        if (BuildConfig.DEBUG && isMockMode) {
            wifiManager.simulateMockConnection(network)
            return
        }
        connectToNetwork(network, password)
    }

    fun onPasswordDismissed() {
        _showPasswordDialog.value = false
        _selectedNetwork.value = null
    }

    private fun connectToNetwork(network: WifiNetwork, password: String?) {
        viewModelScope.launch {
            wifiManager.connectToNetwork(network, password)
        }
    }

    fun disconnectAndRescan() {
        wifiManager.disconnect()
        _selectedNetwork.value = null
    }

    fun retryConnection() {
        val network = _selectedNetwork.value ?: return
        if (network.isSecured) {
            _showPasswordDialog.value = true
        } else {
            connectToNetwork(network, null)
        }
    }

    // -------------------------------------------------------------------------
    // Debug helpers
    // -------------------------------------------------------------------------

    fun injectMockNetworks() {
        isMockMode = true
        wifiManager.injectMockScanResults(
            listOf(
                WifiNetwork("N2C-Device-001",  "aa:bb:cc:11:22:01", rssi = -42, isSecured = true),
                WifiNetwork("N2C-Sensor-002",  "aa:bb:cc:11:22:02", rssi = -61, isSecured = false),
                WifiNetwork("N2C-Logger-003",  "aa:bb:cc:11:22:03", rssi = -78, isSecured = true),
                WifiNetwork("N2C-Gateway-004", "aa:bb:cc:11:22:04", rssi = -88, isSecured = false),
            )
        )
    }

    fun enableWifi() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
            val systemWifiManager = getApplication<Application>()
                .getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            systemWifiManager.setWifiEnabled(true)
        }
        // On API 29+ programmatic enable is blocked by the OS; caller redirects to Settings
    }

    override fun onCleared() {
        super.onCleared()
        wifiManager.cleanup()
    }
}
