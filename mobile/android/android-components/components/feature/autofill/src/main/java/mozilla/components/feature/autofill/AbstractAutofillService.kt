/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.autofill

import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.widget.inline.InlinePresentationSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import mozilla.components.feature.autofill.handler.FillRequestHandler
import mozilla.components.feature.autofill.handler.MAX_LOGINS
import mozilla.components.feature.autofill.structure.toRawStructure

/**
 * Service responsible for implementing Android's Autofill framework.
 */
abstract class AbstractAutofillService : AutofillService() {
    abstract val configuration: AutofillConfiguration

    private val fillHandler by lazy { FillRequestHandler(context = applicationContext, configuration) }

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback,
    ) {
        val appContext = applicationContext
        val config = configuration
        val handler = fillHandler
        val structure = request.fillContexts.lastOrNull()?.structure?.toRawStructure()
        val maxSuggestionCount = request.getMaxSuggestionCount()
        val inlineSpec = request.getInlinePresentationSpec()

        // We are using GlobalScope here instead of a scope bound to the service since the service
        // seems to get destroyed before we invoke a method on the callback. So we need a scope that
        // lives longer than the service.
        @OptIn(DelicateCoroutinesApi::class)
        val job = GlobalScope.launch(Dispatchers.IO) {
            val response = try {
                val responseBuilder = handler.handle(
                    structure,
                    maxSuggestionCount = maxSuggestionCount,
                )
                responseBuilder?.build(
                    appContext,
                    config,
                    inlineSpec,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (isActive) {
                callback.onSuccess(response)
            }
        }
        cancellationSignal.setOnCancelListener {
            job.cancel()
        }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        // This callback should not get invoked since we do not indicate that we are interested in
        // saving any data (yet). If for whatever reason it does get invoked then we pretent that
        // we handled the request successfully. Calling onFailure() requires to pass in a message
        // and on Android systems before Q this message may be shown in a toast.
        callback.onSuccess()
    }
}

internal fun FillRequest.getInlinePresentationSpec(): InlinePresentationSpec? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        return inlineSuggestionsRequest?.inlinePresentationSpecs?.lastOrNull()
    } else {
        return null
    }
}

internal fun FillRequest.getMaxSuggestionCount() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
    ((inlineSuggestionsRequest?.maxSuggestionCount ?: 1) - 1).coerceAtLeast(0) // space for search chip
} else {
    MAX_LOGINS
}
