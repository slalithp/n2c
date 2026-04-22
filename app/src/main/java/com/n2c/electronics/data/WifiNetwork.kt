package com.n2c.electronics.data

data class WifiNetwork(
    val ssid: String,
    val bssid: String,
    val rssi: Int,
    val isSecured: Boolean,
    val capabilities: String = ""
) {
    /** True if the network uses WPA3-SAE (pure or transition mode). */
    val isWpa3: Boolean
        get() = capabilities.contains("SAE")

    /** True if the network uses WPA2-PSK (but not WPA3). */
    val isWpa2Only: Boolean
        get() = (capabilities.contains("WPA2") || capabilities.contains("PSK")) && !isWpa3
    val signalLevel: Int
        get() = when {
            rssi >= -50 -> 4
            rssi >= -65 -> 3
            rssi >= -75 -> 2
            rssi >= -85 -> 1
            else -> 0
        }

    val signalDescription: String
        get() = when (signalLevel) {
            4 -> "Excellent"
            3 -> "Good"
            2 -> "Fair"
            1 -> "Weak"
            else -> "No signal"
        }
}
