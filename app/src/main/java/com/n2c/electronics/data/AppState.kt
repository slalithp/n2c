package com.n2c.electronics.data

sealed class WifiScanState {
    data object Idle : WifiScanState()
    data object WifiDisabled : WifiScanState()
    data object Scanning : WifiScanState()
    data class Results(val networks: List<WifiNetwork>) : WifiScanState()
    data class Error(val message: String) : WifiScanState()
}

sealed class ConnectionState {
    data object Idle : ConnectionState()
    data class Connecting(val ssid: String) : ConnectionState()
    /** Android 10+ shows a system confirmation dialog before the connection proceeds. */
    data class AwaitingSystemDialog(val ssid: String) : ConnectionState()
    data class Connected(val ssid: String) : ConnectionState()
    data class Failed(val ssid: String, val message: String) : ConnectionState()
    data object Disconnected : ConnectionState()
}
