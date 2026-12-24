package com.songtrivia.setup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupStateTest {
    @Test fun continueNeedsAccessAndNotificationsButNotBattery() {
        assertTrue(SetupState(true, true, false).canContinue)
        assertFalse(SetupState(true, true, false).allDone)
        assertFalse(SetupState(false, true, true).canContinue)
        assertFalse(SetupState(true, false, true).canContinue)
        assertTrue(SetupState(true, true, true).allDone)
    }

    @Test fun setupShownUntilContinuedUnlessAllDone() {
        val batteryMissing = SetupState(true, true, false)
        assertTrue(batteryMissing.shouldShowSetup(continued = false, forceSetup = false))
        assertFalse(batteryMissing.shouldShowSetup(continued = true, forceSetup = false))
        assertFalse(SetupState(true, true, true).shouldShowSetup(continued = false, forceSetup = false))
        assertTrue(SetupState(false, true, true).shouldShowSetup(continued = true, forceSetup = false))
        assertTrue(SetupState(true, true, true).shouldShowSetup(continued = true, forceSetup = true))
    }

    @Test fun deniedNotificationPermissionWithoutRationaleOpensSettings() {
        assertTrue(shouldOpenNotificationSettings(granted = false, shouldShowRationale = false))
        assertFalse(shouldOpenNotificationSettings(granted = false, shouldShowRationale = true))
        assertFalse(shouldOpenNotificationSettings(granted = true, shouldShowRationale = false))
    }
}
