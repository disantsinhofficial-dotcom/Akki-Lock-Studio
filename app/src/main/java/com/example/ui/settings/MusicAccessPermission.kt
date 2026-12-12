package com.example.ui.settings

/**
 * Checks Android's colon-separated ENABLED_NOTIFICATION_LISTENERS value.
 * Kept platform-independent so the matching behavior can be unit tested.
 */
internal fun isNotificationListenerEnabled(
    enabledListeners: String?,
    expectedComponent: String
): Boolean {
    if (expectedComponent.isBlank()) return false
    return enabledListeners
        .orEmpty()
        .split(':')
        .any { it.trim().equals(expectedComponent, ignoreCase = true) }
}
