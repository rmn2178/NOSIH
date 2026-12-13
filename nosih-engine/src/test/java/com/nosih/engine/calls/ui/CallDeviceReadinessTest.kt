package com.nosih.engine.calls.ui

import com.nosih.engine.R
import com.nosih.engine.calls.CallConfig
import com.nosih.engine.calls.CallNotifications
import com.nosih.engine.calls.CallRuntimeState
import com.nosih.engine.calls.CallStandbyService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallDeviceReadinessTest {
    @Test fun standbyNotificationRepairTargetsItsOwnChannelWithoutBlockingManualCalls() {
        val device = CallDeviceReadiness(emptyList(), CallNotificationBlock.StandbyChannel, CallBatteryPolicy.Managed)
        assertTrue(device.callNotificationsAllowed)
        assertFalse(device.standbyNotificationsAllowed)
        assertEquals(CallStandbyService.CHANNEL, notificationSettingsChannel(device.notificationBlock))

        val callsBlocked = device.copy(notificationBlock = CallNotificationBlock.CallChannel)
        assertFalse(callsBlocked.callNotificationsAllowed)
        assertFalse(callsBlocked.standbyNotificationsAllowed)
        assertEquals(CallNotifications.CHANNEL, notificationSettingsChannel(callsBlocked.notificationBlock))
        assertNull(notificationSettingsChannel(CallNotificationBlock.Permission))
    }

    @Test fun backgroundStandbyStatusRequiresAService() {
        val config = CallConfig(enabled = true, autoAnswer = true)
        val state = CallRuntimeState(prepared = true, audioReady = true)
        assertEquals(R.string.calls_background_not_running, backgroundStandbyStatus(config, state))
        assertEquals(R.string.calls_background_starting, backgroundStandbyStatus(config, state.copy(backgroundStandbyStarting = true)))

        val service = state.copy(audioReady = false, backgroundStandbyRunning = true)
        assertEquals(R.string.calls_background_running, backgroundStandbyStatus(config, service))
        assertEquals(R.string.calls_background_auto_off, backgroundStandbyStatus(config.copy(autoAnswer = false), service))
    }
}
