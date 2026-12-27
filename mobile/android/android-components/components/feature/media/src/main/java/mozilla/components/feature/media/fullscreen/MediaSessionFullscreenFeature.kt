/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.media.fullscreen

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import mozilla.components.browser.state.selector.findCustomTabOrSelectedTab
import mozilla.components.browser.state.state.SessionState
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.mediasession.MediaSession
import mozilla.components.lib.state.ext.flowScoped
import mozilla.components.support.base.feature.LifecycleAwareFeature

/**
 * Feature that will auto-rotate the device to the correct orientation for the media aspect ratio
 * and keep the screen awake while media is playing in the foreground.
 */
class MediaSessionFullscreenFeature(
    private val activity: Activity,
    private val store: BrowserStore,
    private val tabId: String?,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
) : LifecycleAwareFeature {

    private var orientationScope: CoroutineScope? = null
    private var wakeLockScope: CoroutineScope? = null
    private var wasFullscreen: Boolean = false

    override fun start() {
        wasFullscreen = false
        orientationScope = store.flowScoped(dispatcher = mainDispatcher) { flow ->
            flow.map { browserState ->
                browserState.findCustomTabOrSelectedTab(tabId)
                    ?.takeIf { it.mediaSessionState?.fullscreen == true }
            }.distinctUntilChanged { oldTab, newTab ->
                oldTab.hasSameOrientationInformationAs(newTab)
            }.collect { fullscreenTab ->
                if (fullscreenTab != null) {
                    wasFullscreen = true
                    setOrientationForTabState(fullscreenTab)
                } else if (wasFullscreen) {
                    wasFullscreen = false
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER
                }
            }
        }

        wakeLockScope = store.flowScoped(dispatcher = mainDispatcher) { flow ->
            flow.map { browserState ->
                browserState.findCustomTabOrSelectedTab(tabId)
                    ?.mediaSessionState?.playbackState == MediaSession.PlaybackState.PLAYING
            }.distinctUntilChanged().collect { shouldKeepScreenOn ->
                if (shouldKeepScreenOn) {
                    activity.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    activity.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }

    @Suppress("SourceLockedOrientationActivity") // We deliberately want to lock the orientation here.
    private fun setOrientationForTabState(activeTabState: SessionState) {
        when (activeTabState.mediaSessionState?.elementMetadata?.portrait) {
            true ->
                activity.requestedOrientation =
                    ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT

            false ->
                if (activity.isInPictureInPictureMode) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                } else {
                    activity.requestedOrientation =
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }

            null -> activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER
        }
    }

    private fun SessionState?.hasSameOrientationInformationAs(other: SessionState?): Boolean =
        this?.id == other?.id &&
            this?.mediaSessionState?.fullscreen == other?.mediaSessionState?.fullscreen &&
            this?.mediaSessionState?.playbackState == other?.mediaSessionState?.playbackState &&
            this?.mediaSessionState?.elementMetadata == other?.mediaSessionState?.elementMetadata &&
            this?.content?.pictureInPictureEnabled == other?.content?.pictureInPictureEnabled

    override fun stop() {
        orientationScope?.cancel()
        orientationScope = null
        wakeLockScope?.cancel()
        wakeLockScope = null
        wasFullscreen = false
        activity.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
