package health.athletedata.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnboardingTest {
    @Before fun de() { I18n.lang = "de" }

    @Test fun parsesConnectedApps() {
        val text = "Your athletedata plan is ACTIVE (billing status: active). Training-data tools are available. " +
            "Apps connected to this athletedata account right now: garmin, google-calendar, google_health, hevy, rouvy, whoop, withings. That was read live."
        val apps = Onboarding.connectedApps(text)
        assertEquals(listOf("garmin", "google-calendar", "google_health", "hevy", "rouvy", "whoop", "withings"), apps)
        assertEquals("Google Kalender", Onboarding.appName("google-calendar"))
        assertTrue(Onboarding.active(text))
        assertTrue(Onboarding.tips(apps).isEmpty())
        assertEquals(3, Onboarding.tips(emptyList()).size)
        assertEquals(emptyList<String>(), Onboarding.connectedApps("Apps connected to this athletedata account right now: none."))
    }
}
