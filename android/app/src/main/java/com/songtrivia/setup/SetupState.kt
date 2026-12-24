package com.songtrivia.setup

/** What the app still needs from the user. Battery is recommended, not required. */
data class SetupState(
    val hasNotificationAccess: Boolean,
    val canPostNotifications: Boolean,
    val isBatteryUnrestricted: Boolean,
) {
    val canContinue: Boolean get() = hasNotificationAccess && canPostNotifications
    val allDone: Boolean get() = canContinue && isBatteryUnrestricted
}
