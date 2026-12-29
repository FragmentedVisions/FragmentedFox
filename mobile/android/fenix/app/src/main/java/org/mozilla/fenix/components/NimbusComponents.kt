/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.components

import android.content.Context
import mozilla.appservices.remotesettings.RemoteSettingsService
import mozilla.components.ExperimentalAndroidComponentsApi
import mozilla.components.service.nimbus.NimbusApi
import org.mozilla.experiments.nimbus.NimbusEventStore
import org.mozilla.fenix.BuildConfig
import org.mozilla.fenix.experiments.createNimbus
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.perf.lazyMonitored

/**
 * Component group for access to Nimbus and other Nimbus services.
 */
@OptIn(ExperimentalAndroidComponentsApi::class)
class NimbusComponents(
    private val context: Context,
    remoteSettingsService: RemoteSettingsService?,
) {

    /**
     * The main entry point for the Nimbus SDK. Note that almost all access to feature configuration
     * should be mediated through a FML generated class, e.g. [FxNimbus].
     */
    val sdk: NimbusApi by lazyMonitored {
        createNimbus(
            context,
            context.components.settings,
            BuildConfig.NIMBUS_ENDPOINT,
            remoteSettingsService,
        )
    }

    /**
     * Convenience method for getting the event store from the SDK.
     */
    val events: NimbusEventStore by lazyMonitored {
        sdk.events
    }
}
