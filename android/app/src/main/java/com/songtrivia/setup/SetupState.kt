package com.songtrivia.setup

/** What the app still needs from the user. Battery is recommended, not required. */
data class SetupState(
    val hasNotificationAccess: Boolean,
    val canPostNotifications: Boolean,
    val isBatteryUnrestricted: Boolean,
) {
    val canContinue: Boolean get() = hasNotificationAccess && canPostNotifications
    val allDone: Boolean get() = canContinue && isBatteryUnrestricted

    /** Setup shows until the user taps Continue (skipped when everything is done), or when asked for again. */
    fun shouldShowSetup(continued: Boolean, forceSetup: Boolean): Boolean =
        !canContinue || forceSetup || (!continued && !allDone)
}

/**
 * After the notification permission request: when it's denied and Android won't show the dialog again
 * (no rationale), the only way forward is the app's notification settings page.
 */
fun shouldOpenNotificationSettings(granted: Boolean, shouldShowRationale: Boolean): Boolean =
    !granted && !shouldShowRationale
