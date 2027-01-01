/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.webauthn

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.IntentSender
import mozilla.components.concept.engine.Engine
import mozilla.components.concept.engine.activity.ActivityDelegate
import mozilla.components.support.base.feature.ActivityResultHandler
import mozilla.components.support.base.feature.LifecycleAwareFeature
import mozilla.components.support.base.log.logger.Logger
import java.lang.ref.WeakReference

/**
 * A feature that implementing the [ActivityDelegate] to adds support
 * for [WebAuthn](https://tools.ietf.org/html/rfc8809).
 */
class WebAuthnFeature(
    private val engine: Engine,
    private val activity: Activity,
    private val exitFullScreen: (String?) -> Unit,
    private val currentTab: () -> String?,
) : LifecycleAwareFeature, ActivityResultHandler, ActivityDelegate {
    private val logger = Logger("WebAuthnFeature")
    private var activeRequestCode = ACTIVITY_REQUEST_CODE
    private var nextRequestCode = ACTIVITY_REQUEST_CODE
    private var callbackRef: ((Intent?) -> Unit)? = null

    override fun start() {
        engine.registerActivityDelegate(this)
        registered = WeakReference(this)
    }

    override fun stop() {
        // Another activity may have registered its own delegate since this one started.
        if (registered?.get() === this) {
            engine.unregisterActivityDelegate()
            registered = null
        }
    }

    override fun onActivityResult(requestCode: Int, data: Intent?, resultCode: Int): Boolean {
        logger.info(
            "Received activity result with " +
                "code: $requestCode " +
                "and original request code: $activeRequestCode",
        )

        val callback = callbackRef
        if (callback == null || requestCode != activeRequestCode) {
            return false
        }

        callbackRef = null
        callback.invoke(if (resultCode == Activity.RESULT_OK) data else null)

        return true
    }

    override fun startIntentSenderForResult(intent: IntentSender, onResult: (Intent?) -> Unit) {
        if (activity.isFinishing || activity.isDestroyed) {
            onResult(null)
            return
        }
        activeRequestCode = nextRequestCode
        nextRequestCode = if (nextRequestCode >= MAX_ACTIVITY_REQUEST_CODE) {
            ACTIVITY_REQUEST_CODE
        } else {
            nextRequestCode + 1
        }
        logger.info("Received activity delegate request with code: $activeRequestCode")
        callbackRef?.invoke(null)
        callbackRef = onResult
        exitFullScreen(currentTab())
        try {
            activity.startIntentSenderForResult(intent, activeRequestCode, null, 0, 0, 0)
        } catch (e: IntentSender.SendIntentException) {
            logger.error("Failed to launch WebAuthn intent sender", e)
            callbackRef = null
            onResult(null)
        } catch (e: ActivityNotFoundException) {
            logger.error("No activity found to handle WebAuthn intent sender", e)
            callbackRef = null
            onResult(null)
        } catch (e: SecurityException) {
            logger.error("Security exception launching WebAuthn intent sender", e)
            callbackRef = null
            onResult(null)
        }
    }

    companion object {
        const val ACTIVITY_REQUEST_CODE = 10
        private const val MAX_ACTIVITY_REQUEST_CODE = 99
        private var registered: WeakReference<WebAuthnFeature>? = null
    }
}
