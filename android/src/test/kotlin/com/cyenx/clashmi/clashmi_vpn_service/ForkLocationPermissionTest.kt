package com.cyenx.clashmi.clashmi_vpn_service

import kotlin.test.Test
import kotlin.test.assertEquals

internal class ForkLocationPermissionTest {
    @Test
    fun autoPauseNeedsPreciseAndBackgroundAccessAndLocationService() {
        val allowed = NetworkLocationAccess(true, true, true)
        assertEquals(true, allowed.canPause)
        assertEquals(false, allowed.copy(foreground = false).canPause)
        assertEquals(false, allowed.copy(background = false).canPause)
        assertEquals(false, allowed.copy(locationEnabled = false).canPause)
    }

    @Test
    fun foregroundMustPrecedeSeparateBackgroundRequest() {
        assertEquals("foreground", forkLocationRequest(36, false, false))
        assertEquals("settings", forkLocationRequest(36, true, false))
        assertEquals("background", forkLocationRequest(29, true, false))
        assertEquals("none", forkLocationRequest(28, true, false))
        assertEquals("none", forkLocationRequest(36, true, true))
    }
}
