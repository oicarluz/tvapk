package br.com.cajuz.tv

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeSleepStatusTest {
    @Test fun hiddenPreferenceSkipsSystemQueries() {
        assertEquals(0, HomeSleepStatus.visibleMinutes(false, { error("Unexpected permission check") }, { error("Unexpected timer check") }))
    }

    @Test fun allowedOverlayOwnsTheCountdown() {
        assertEquals(0, HomeSleepStatus.visibleMinutes(true, { true }, { error("Unexpected timer check") }))
    }

    @Test fun homeShowsRemainingMinutesOnlyWhileTimerExists() {
        assertEquals(5, HomeSleepStatus.visibleMinutes(true, { false }, { 5 }))
        assertEquals(0, HomeSleepStatus.visibleMinutes(true, { false }, { 0 }))
    }
}
