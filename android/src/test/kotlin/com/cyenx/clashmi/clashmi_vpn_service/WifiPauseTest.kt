package com.cyenx.clashmi.clashmi_vpn_service

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WifiPauseTest {
    private val policy = WifiPausePolicy()
    private val settings = WifiPauseSettings(true, setOf("Home", "Studio"), 3)
    private fun decide(name: String?, now: Long = 0, start: Boolean = false, paused: Boolean = false) =
        policy.decide(settings, name?.let { WifiNetwork(1, it) }, now, start, paused)

    @Test fun stoppedSessionRejectsQueuedTransitionsEvenAfterRestart() {
        val session = VpnSession()
        val first = session.start()
        assertEquals(first, session.start())
        val pending = { session.isCurrent(first) }
        session.stop()
        assertEquals(false, pending())
        val second = session.start()
        assertEquals(false, pending())
        assertEquals(false, session.stop(first))
        assertEquals(true, session.isCurrent(second))
        assertEquals(true, session.stop(second))
        assertNull(session.current)
    }

    @Test fun exactMatchAndUnknown() {
        assertEquals("Home", wifiName("\"Home\""))
        assertEquals(" Home ", wifiName("\" Home \""))
        assertNull(wifiName("<unknown ssid>"))
        assertNull(wifiName("\"\""))
        assertEquals(WifiAction.Run, decide("home", start = true))
        assertEquals(WifiAction.Run, decide(null, paused = true))
        assertEquals(WifiAction.Pause, decide("Home", start = true))
    }

    @Test fun waitForStableWifiWithoutExtendingOnRepeatedCallbacks() {
        assertEquals(WifiAction.Wait(3000), decide("Home"))
        assertEquals(WifiAction.Wait(1), decide("Home", 2999))
        assertEquals(WifiAction.Pause, decide("Home", 3000))
        assertEquals(WifiAction.Pause, decide("Studio", 3100, paused = true))
        assertEquals(WifiAction.Run, decide(null, 3200, paused = true))
    }

    @Test fun cancelPendingAndStartOverOnAnotherNetwork() {
        decide("Home")
        assertEquals(WifiAction.Run, decide("Cafe", 2800))
        assertEquals(WifiAction.Wait(3000), decide("Home", 3000))
        assertEquals(WifiAction.Wait(3000), decide("Studio", 4000))
        assertEquals(WifiAction.Run, policy.decide(settings.copy(enabled = false), WifiNetwork(1,"Studio"), 7500, false, true))
    }

    @Test fun manualResumeOnlyLastsForThisWifi() {
        decide("Home", start = true)
        policy.resume("Home")
        assertEquals(WifiAction.Run, decide("Home", paused = true))
        assertEquals(WifiAction.Run, decide("Home", 4000))
        assertEquals(WifiAction.Run, decide(null, 5000))
        assertEquals(WifiAction.Wait(3000), decide("Home", 6000))
        decide("Home", start = true)
        policy.resume("Home")
        assertEquals(WifiAction.Wait(3000), decide("Studio", 6100))
        policy.reset()
        assertEquals(WifiAction.Pause, decide("Home", start = true))
    }

    @Test fun changingSettingsOrLosingEligibilityResumes() {
        assertEquals(WifiAction.Pause, policy.decide(settings.copy(delaySeconds = 0), WifiNetwork(1,"Home"), 0, false, false))
        assertEquals(WifiAction.Run, policy.decide(settings.copy(ssids = emptySet()), WifiNetwork(1,"Home"), 1, false, true))
        assertEquals(WifiAction.Run, policy.decide(WifiPauseSettings(), WifiNetwork(1,"Home"), 2, true, false))
    }

    @Test fun redactionCannotPauseANewNetworkOrCancelAnExistingOverride() {
        val hidden = WifiNetwork(1, null)
        assertEquals(WifiAction.Run, policy.decide(settings, hidden, 0))
        decide("Home", start = true)
        assertEquals(WifiAction.Pause, policy.decide(settings, hidden, 1, paused = true))
        policy.resume("Home")
        assertEquals(WifiAction.Run, policy.decide(settings, hidden, 2))
        assertEquals(WifiAction.Run, decide("Home", 3))
        assertEquals(WifiAction.Run, policy.decide(settings, WifiNetwork(2, null), 4, paused = true))
        assertEquals(WifiAction.Wait(3000), decide("Home", 5))
    }

    @Test fun roamAndLeave() {
        decide("Home", start = true)
        assertEquals(WifiAction.Pause, policy.decide(settings, WifiNetwork(2, "Home"), 1, paused = true))
        assertEquals(WifiAction.Run, policy.decide(settings, WifiNetwork(3, null), 2, paused = true))
        assertEquals(WifiAction.Wait(3000), decide("Home", 3))
        assertEquals(WifiAction.Wait(3000), policy.decide(settings, WifiNetwork(4, "Home"), 2900))
    }
}
