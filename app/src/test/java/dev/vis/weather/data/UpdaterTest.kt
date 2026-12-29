package dev.vis.weather.data

import org.junit.Assert.*
import org.junit.Test

class UpdaterTest {
    @Test fun onlyAcceptMatchingPhoneAsset() {
        assertTrue(Updater.isPhoneApk("Expressive-Weather-Minimal-1.13.0.apk", "1.13.0"))
        listOf("app-debug.apk", "wear.apk", "Expressive-Weather-Minimal-1.12.0.apk",
            "Expressive-Weather-Minimal-1.13.0.apk.sha256").forEach {
            assertFalse(Updater.isPhoneApk(it, "1.13.0"))
        }
    }

    @Test fun onlyOfferNewerReleases() {
        assertTrue(Updater.isNewer("1.13.0", "1.12.0-glass-minimal"))
        assertTrue(Updater.isNewer("1.13.10", "1.13.9"))
        assertFalse(Updater.isNewer("1.13.0", "1.13.0"))
        assertFalse(Updater.isNewer("1.12.9", "1.13.0"))
    }

    @Test fun forkIsUpdateSource() {
        assertEquals("PatheticNeatness/expressive-weather", Updater.REPO)
    }
}
