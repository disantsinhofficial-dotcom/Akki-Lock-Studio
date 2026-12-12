package com.example.wallpaper

/** Pure battery-state formatting shared by editor previews and the wallpaper renderer. */
data class BatteryStatus(
    val percentage: Int?,
    val isCharging: Boolean,
    val isFull: Boolean
) {
    val stateLabel: String
        get() = when {
            isFull -> "Full"
            isCharging -> "Charging"
            percentage == null -> "Status unavailable"
            else -> "On battery"
        }

    fun compactLabel(): String = percentage?.let { "Battery $it% • $stateLabel" } ?: "Battery unavailable"

    companion object {
        fun from(level: Int, scale: Int, status: Int): BatteryStatus {
            val percentage = if (level in 0..1000 && scale > 0) {
                (level * 100 / scale).coerceIn(0, 100)
            } else null
            return BatteryStatus(
                percentage = percentage,
                isCharging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING,
                isFull = status == android.os.BatteryManager.BATTERY_STATUS_FULL
            )
        }
    }
}
