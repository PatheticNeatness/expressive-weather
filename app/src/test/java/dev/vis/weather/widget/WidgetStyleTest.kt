package dev.vis.weather.widget

import org.junit.Assert.*
import org.junit.Test

class WidgetStyleTest {
    @Test fun allHoursUseDisplayedDigits() {
        for (hour in 0..23) for (use24 in listOf(true, false)) {
            val label = (if (use24) hour else (hour % 12).takeIf { it != 0 } ?: 12).toString().padStart(2, '0')
            assertEquals((label[0] == '1') to (label[1] == '1'), hourAccents(hour, use24))
        }
    }

    @Test fun transparencyHasBothEndpointsAndPreservesLegacyTint() {
        for (channel in 0..255) {
            assertEquals(255, glassAlpha(channel, 0))
            assertEquals(0, glassAlpha(channel, 100))
            assertEquals(channel, glassAlpha(channel, 65))
            for (p in 1..100) assertTrue(glassAlpha(channel, p) <= glassAlpha(channel, p - 1))
        }
    }
}
