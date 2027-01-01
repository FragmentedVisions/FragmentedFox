/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.onboarding

import io.mockk.mockk
import io.mockk.verify
import mozilla.components.support.test.robolectric.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.settings.SupportUtils
import org.mozilla.fenix.utils.Settings
import org.robolectric.RobolectricTestRunner

private const val TIME_IN_MILLIS = 1759926358L

@RunWith(RobolectricTestRunner::class)
class DefaultOnboardingTermsOfServiceEventHandlerTest {

    private lateinit var eventHandler: DefaultOnboardingTermsOfServiceEventHandler
    private lateinit var telemetryRecorder: OnboardingTelemetryRecorder
    private lateinit var settings: Settings

    private var openLinkUrl: String? = null
    private var gleanStarted = false

    @Before
    fun setup() {
        openLinkUrl = null
        gleanStarted = false

        telemetryRecorder = mockk(relaxed = true)
        settings = Settings(testContext)

        eventHandler = DefaultOnboardingTermsOfServiceEventHandler(
            telemetryRecorder = telemetryRecorder,
            openLink = { openLinkUrl = it },
            settings = settings,
            startGlean = { gleanStarted = true },
        )
    }

    @Test
    fun onTermsOfServiceLinkClicked() {
        val url = "terms-of-services"

        eventHandler.onTermsOfServiceLinkClicked(url)

        verify {
            telemetryRecorder.onTermsOfServiceLinkClick()
        }
        assertEquals(url, openLinkUrl)
    }

    @Test
    fun `GIVEN blank url WHEN onTermsOfServiceLinkClicked THEN falls back to FragmentedFox license url`() {
        eventHandler.onTermsOfServiceLinkClicked("   ")

        verify {
            telemetryRecorder.onTermsOfServiceLinkClick()
        }
        assertEquals(SupportUtils.FRAGMENTEDFOX_LICENSE_URL, openLinkUrl)
    }

    @Test
    fun onPrivacyNoticeLinkClicked() {
        val url = "privacy-notice"

        eventHandler.onPrivacyNoticeLinkClicked(url)

        verify {
            telemetryRecorder.onTermsOfServicePrivacyNoticeLinkClick()
        }
        assertEquals(url, openLinkUrl)
    }

    @Test
    fun `GIVEN empty url WHEN onPrivacyNoticeLinkClicked THEN falls back to FragmentedFox about url`() {
        eventHandler.onPrivacyNoticeLinkClicked("")

        verify {
            telemetryRecorder.onTermsOfServicePrivacyNoticeLinkClick()
        }
        assertEquals(SupportUtils.FRAGMENTEDFOX_ABOUT_URL, openLinkUrl)
    }

    @Test
    fun onAcceptTermsButtonClicked() {
        eventHandler.onAcceptTermsButtonClicked(nowMillis = TIME_IN_MILLIS)

        verify {
            telemetryRecorder.onTermsOfServiceManagerAcceptTermsButtonClick()
        }

        assert(settings.hasAcceptedTermsOfService)
        assertEquals(5, settings.termsOfUseAcceptedVersion)
        assertEquals(TIME_IN_MILLIS, settings.termsOfUseAcceptedTimeInMillis)
        assertTrue(gleanStarted)
    }
}
