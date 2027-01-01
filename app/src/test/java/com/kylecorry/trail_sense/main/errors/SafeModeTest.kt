package com.kylecorry.trail_sense.main.errors

import android.app.ApplicationExitInfo
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SafeModeTest {

    private val swipedAway = ApplicationExitInfo.REASON_USER_REQUESTED to "remove task"
    private val xiaomiSwipedAway = ApplicationExitInfo.REASON_OTHER to "SwipeUpClean"
    private val crashed = ApplicationExitInfo.REASON_CRASH to "crash"

    @Test
    fun `ignores rapid starts after swiping away on Xiaomi`() {
        assertFalse(SafeMode.shouldEnterSafeMode(73_454, 50_956, 39_586) {
            SafeMode.isOnlyClosedByUser(listOf(xiaomiSwipedAway, xiaomiSwipedAway))
        })
    }

    @Test
    fun `recognizes user requested exits`() {
        assertTrue(SafeMode.isOnlyClosedByUser(listOf(swipedAway)))
    }

    @Test
    fun `keeps crash protection when the error screen is swiped away`() {
        assertFalse(SafeMode.isOnlyClosedByUser(listOf(swipedAway, crashed)))
        assertFalse(SafeMode.isOnlyClosedByUser(listOf(swipedAway, ApplicationExitInfo.REASON_CRASH_NATIVE to null)))
        assertFalse(SafeMode.isOnlyClosedByUser(listOf(swipedAway, ApplicationExitInfo.REASON_ANR to null)))
    }

    @Test
    fun `keeps crash protection for unknown exits`() {
        assertFalse(SafeMode.isOnlyClosedByUser(emptyList()))
        assertFalse(SafeMode.isOnlyClosedByUser(listOf(ApplicationExitInfo.REASON_OTHER to null)))
        assertTrue(SafeMode.shouldEnterSafeMode(90_000, 60_000, 30_000) { false })
    }

    @Test
    fun `skips exit lookup outside restart window`() {
        assertFalse(SafeMode.shouldEnterSafeMode(90_001, 60_000, 30_000) { error("Unexpected lookup") })
        assertFalse(SafeMode.shouldEnterSafeMode(90_000, 60_000, 29_999) { error("Unexpected lookup") })
    }
}
