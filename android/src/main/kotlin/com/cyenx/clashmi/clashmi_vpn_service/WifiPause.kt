package com.cyenx.clashmi.clashmi_vpn_service

internal fun wifiName(raw: String?): String? {
    if (raw == null || raw == "<unknown ssid>") return null
    return raw.removeSurrounding("\"").takeUnless { it.isBlank() }
}

internal data class WifiPauseSettings(
    val enabled: Boolean = false,
    val ssids: Set<String> = emptySet(),
    val delaySeconds: Int = 3,
)

internal data class WifiNetwork(val handle: Long, val ssid: String?)

internal sealed interface WifiAction {
    data object Run : WifiAction
    data object Pause : WifiAction
    data class Wait(val millis: Long) : WifiAction
}

internal class WifiPausePolicy {
    private var matched: WifiNetwork? = null
    private var since = 0L
    private var resumed = false
    val ssid get() = matched?.ssid

    fun reset() {
        matched = null
        resumed = false
    }

    fun resume(name: String) {
        if (ssid == name) resumed = true
    }

    fun decide(
        settings: WifiPauseSettings,
        network: WifiNetwork?,
        now: Long,
        starting: Boolean = false,
        paused: Boolean = false,
    ): WifiAction {
        val sameNetwork = network != null && matched?.handle == network.handle
        val name = network?.ssid ?: ssid.takeIf { sameNetwork && (paused || resumed) }
        if (!settings.enabled || network == null || name == null || name !in settings.ssids) {
            reset()
            return WifiAction.Run
        }
        if (name != ssid) {
            resumed = false
            since = now
        } else if (!sameNetwork && !paused && !resumed) {
            since = now
        }
        matched = WifiNetwork(network.handle, name)
        if (resumed) return WifiAction.Run
        val remaining = settings.delaySeconds * 1000L - (now - since)
        if (!starting && !paused && remaining > 0) return WifiAction.Wait(remaining)
        return WifiAction.Pause
    }
}

internal class VpnSession {
    @Volatile var current: Any? = null
        private set

    @Synchronized fun start(): Any = current ?: Any().also { current = it }

    fun isCurrent(token: Any) = current === token

    @Synchronized fun stop(token: Any? = null): Boolean {
        if (token != null && !isCurrent(token)) return false
        current = null
        return true
    }
}
