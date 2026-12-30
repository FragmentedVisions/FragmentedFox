/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.StrictMode
import androidx.annotation.VisibleForTesting
import mozilla.components.feature.intent.ext.sanitize
import mozilla.components.feature.intent.processing.IntentProcessor
import mozilla.components.feature.intent.processing.TabIntentProcessor.Companion.EXTRA_APP_LINK_LAUNCH_TYPE
import mozilla.components.feature.webnotifications.WebNotificationIntentProcessor
import mozilla.components.support.base.log.logger.Logger
import mozilla.components.support.utils.EXTRA_ACTIVITY_REFERRER_CATEGORY
import mozilla.components.support.utils.EXTRA_ACTIVITY_REFERRER_PACKAGE
import mozilla.components.support.utils.INTENT_TYPE_PDF
import mozilla.components.support.utils.ext.packageManagerCompatHelper
import mozilla.components.support.utils.toSafeIntent
import org.mozilla.fenix.GleanMetrics.Events
import org.mozilla.fenix.HomeActivity.Companion.PRIVATE_BROWSING_MODE
import org.mozilla.fenix.components.IntentProcessorType
import org.mozilla.fenix.components.getType
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.perf.MarkersActivityLifecycleCallbacks
import org.mozilla.fenix.perf.StartupTimeline
import org.mozilla.fenix.shortcut.NewTabShortcutIntentProcessor

/**
 * Processes incoming intents and sends them to the corresponding activity.
 */
class IntentReceiverActivity : Activity() {

    private val logger = Logger("IntentReceiverActivity")

    @VisibleForTesting
    override fun onCreate(savedInstanceState: Bundle?) {
        // DO NOT MOVE ANYTHING ABOVE THIS getProfilerTime CALL.
        val startTimeProfiler = components.core.engine.profiler?.getProfilerTime()

        // The intent property is nullable, but the rest of the code below
        // assumes it is not. If it's null, then we make a new one and open
        // the HomeActivity.
        val intent = intent?.let { Intent(it) } ?: Intent()
        intent.sanitize().stripUnwantedFlags()

        // DO NOT MOVE the app link intent launch type setting below the super.onCreate call
        // as it impacts the activity lifecycle observer and causes false launch type detection.
        // e.g. COLD launch is interpreted as WARM due to [Activity.onActivityCreated] being called
        // earlier.
        if (intent.dataString != null) { // data is null when there's no URI to load, e.g. Search widget.
            val type = components.appLinkIntentLaunchTypeProvider.getExternalIntentLaunchType(HomeActivity::class.java)
            intent.putExtra(EXTRA_APP_LINK_LAUNCH_TYPE, type)
        }

        // StrictMode violation on certain devices such as Samsung
        components.strictMode.allowViolation(StrictMode::allowThreadDiskReads) {
            super.onCreate(savedInstanceState)
        }

        processIntent(intent)

        components.core.engine.profiler?.addMarker(
            MarkersActivityLifecycleCallbacks.MARKER_NAME,
            startTimeProfiler,
            "IntentReceiverActivity.onCreate",
        )
        StartupTimeline.onActivityCreateEndIntentReceiver() // DO NOT MOVE ANYTHING BELOW HERE.
    }

    fun processIntent(intent: Intent) {
        // Call process for side effects, short on the first that returns true

        val isWebNotification = WebNotificationIntentProcessor.isWebNotificationIntent(intent)
        var private = if (isWebNotification) {
            WebNotificationIntentProcessor.isPrivateWebNotification(intent)
        } else {
            components.settings.openLinksInAPrivateTab
        }
        if (!isWebNotification && !private) {
            // if PRIVATE_BROWSING_MODE is already set to true, honor that
            private = intent.getBooleanExtra(PRIVATE_BROWSING_MODE, false)
        }
        intent.putExtra(PRIVATE_BROWSING_MODE, private)
        if (private) {
            Events.openedLink.record(Events.OpenedLinkExtra("PRIVATE"))
        } else {
            Events.openedLink.record(Events.OpenedLinkExtra("NORMAL"))
        }

        addReferrerInformation(intent)

        if (intent.type == INTENT_TYPE_PDF) {
            val referrerIsFenix =
                intent.toSafeIntent().getStringExtra(EXTRA_ACTIVITY_REFERRER_PACKAGE) == packageName
            Events.openedExtPdf.record(Events.OpenedExtPdfExtra(referrerIsFenix))
            if (!referrerIsFenix) {
                intent.toSafeIntent().data?.let(::persistUriReadPermission)
            }
        }

        val processor = getIntentProcessors(private).firstOrNull { it.process(intent) }
        val intentProcessorType = components.intentProcessors.getType(processor)
        val isWebApp = processor != null && components.intentProcessors.externalAppIntentProcessors.contains(processor)
        if (isWebApp) {
            intent.putExtra(PRIVATE_BROWSING_MODE, false)
        }

        if (intentProcessorType.shouldOpenToBrowser(intent)) {
            components.core.engine.speculativeCreateSession(private = if (isWebApp) false else private)
        }

        launch(intent, intentProcessorType)
    }

    private fun persistUriReadPermission(uri: Uri) {
        if (uri.scheme != android.content.ContentResolver.SCHEME_CONTENT) {
            return
        }
        try {
            val takeFlags: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION
            contentResolver.takePersistableUriPermission(uri, takeFlags)
        } catch (securityException: SecurityException) {
            logger.debug("UriPermission could not be persisted", securityException)
        } catch (e: IllegalArgumentException) {
            logger.debug("UriPermission could not be persisted", e)
        } catch (e: UnsupportedOperationException) {
            logger.debug("UriPermission could not be persisted", e)
        }
    }

    @VisibleForTesting
    internal fun launch(intent: Intent, intentProcessorType: IntentProcessorType) {
        intent.setClassName(applicationContext, intentProcessorType.activityClassName)
        intent.removeExtra(org.mozilla.fenix.components.share.QR_CODE_URI_KEY)
        intent.removeExtra(org.mozilla.fenix.components.share.SHARE_SHEET_TOKEN_KEY)
        intent.removeExtra(HomeActivity.OPEN_PASSWORD_MANAGER)
        intent.removeExtra(HomeActivity.START_IN_RECENTS_SCREEN)
        intent.removeExtra(Intent.EXTRA_REFERRER)
        intent.removeExtra(Intent.EXTRA_REFERRER_NAME)

        intent.putExtra(
            HomeActivity.OPEN_TO_BROWSER,
            intentProcessorType.shouldOpenToBrowser(intent),
        )
        // StrictMode violation on certain devices such as Samsung
        try {
            components.strictMode.allowViolation(StrictMode::allowThreadDiskReads) {
                startActivity(intent)
            }
        } catch (e: RuntimeException) {
            logger.error("Failed to launch target activity from IntentReceiverActivity", e)
        } finally {
            finish() // must finish() after starting the other activity
        }
    }

    private fun getIntentProcessors(private: Boolean): List<IntentProcessor> {
        val modeDependentProcessors = if (private) {
            listOf(
                components.intentProcessors.privateCustomTabIntentProcessor,
                components.intentProcessors.privateIntentProcessor,
            )
        } else {
            listOf(
                components.intentProcessors.customTabIntentProcessor,
                components.intentProcessors.intentProcessor,
            )
        }

        return components.intentProcessors.externalAppIntentProcessors +
            components.intentProcessors.webNotificationsIntentProcessor +
            components.intentProcessors.passwordManagerIntentProcessor +
            modeDependentProcessors +
            NewTabShortcutIntentProcessor()
    }

    private fun addReferrerInformation(intent: Intent) {
        intent.removeExtra(EXTRA_ACTIVITY_REFERRER_PACKAGE)
        intent.removeExtra(EXTRA_ACTIVITY_REFERRER_CATEGORY)

        val referrerPackage: String? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            launchedFromPackage
        } else {
            // Strip caller-supplied referrer extras so Activity.getReferrer() reflects only mReferrer.
            getIntent()?.removeExtra(Intent.EXTRA_REFERRER)
            getIntent()?.removeExtra(Intent.EXTRA_REFERRER_NAME)
            @Suppress("TooGenericExceptionCaught")
            val r = try {
                referrer
            } catch (_: RuntimeException) {
                return
            }
            if (r?.scheme == "android-app") r.host else null
        }

        referrerPackage ?: return
        intent.putExtra(EXTRA_ACTIVITY_REFERRER_PACKAGE, referrerPackage)
        try {
            val category = packageManagerCompatHelper.getApplicationInfoCompat(referrerPackage, 0).category
            intent.putExtra(EXTRA_ACTIVITY_REFERRER_CATEGORY, category)
        } catch (_: PackageManager.NameNotFoundException) {
            // At least we tried.
        }
    }
}

private fun Intent.stripUnwantedFlags() {
    // Explicitly remove the new task and clear task flags (Our browser activity is a single
    // task activity and we never want to start a second task here).
    flags = flags and Intent.FLAG_ACTIVITY_NEW_TASK.inv()
    flags = flags and Intent.FLAG_ACTIVITY_CLEAR_TASK.inv()

    // IntentReceiverActivity is started with the "excludeFromRecents" flag (set in manifest). We
    // do not want to propagate this flag from the intent receiver activity to the browser.
    flags = flags and Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS.inv()
}
