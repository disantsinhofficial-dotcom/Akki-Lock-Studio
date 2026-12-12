package com.example.wallpaper

import android.os.BatteryManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryStatusTest {
    @Test
    fun formatsPercentageAndDischargingState() {
        val status = BatteryStatus.from(75, 100, BatteryManager.BATTERY_STATUS_DISCHARGING)
        assertEquals(75, status.percentage)
        assertEquals("On battery", status.stateLabel)
        assertEquals("Battery 75% • On battery", status.compactLabel())
    }

    @Test
    fun identifiesChargingAndFullStates() {
        val charging = BatteryStatus.from(42, 100, BatteryManager.BATTERY_STATUS_CHARGING)
        val full = BatteryStatus.from(100, 100, BatteryManager.BATTERY_STATUS_FULL)
        assertTrue(charging.isCharging)
        assertEquals("Charging", charging.stateLabel)
        assertTrue(full.isFull)
        assertEquals("Full", full.stateLabel)
    }

    @Test
    fun handlesInvalidBatteryReadingsSafely() {
        val status = BatteryStatus.from(-1, 0, BatteryManager.BATTERY_STATUS_UNKNOWN)
        assertNull(status.percentage)
        assertFalse(status.isCharging)
        assertEquals("Battery unavailable", status.compactLabel())
    }

    @Test
    fun clampsPercentageToValidRange() {
        assertEquals(100, BatteryStatus.from(150, 100, BatteryManager.BATTERY_STATUS_DISCHARGING).percentage)
    }
}
