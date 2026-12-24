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
}
