/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.accounts

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import mozilla.components.concept.sync.FxAEntryPoint
import mozilla.components.service.fxa.manager.FxaAccountManager
import kotlin.coroutines.CoroutineContext

/**
 * Ties together an account manager with a session manager/tabs implementation, facilitating an
 * authentication flow.
 * @property accountManager [FxaAccountManager].
 * @property coroutineContext The context which will be used to execute network requests necessary
 * to initiate authentication. Note that [onBeginAuthentication] will be executed using this context.
 * @property onBeginAuthentication A lambda function that receives the authentication url.
 * Executed on [coroutineContext].
 */
class FirefoxAccountsAuthFeature(
    private val accountManager: FxaAccountManager,
    private val coroutineContext: CoroutineContext = Dispatchers.IO,
    private val onBeginAuthentication: (Context, String) -> Unit = { _, _ -> },
) {
    /**
     * Begins Email authentication, launching `onBeginAuthentication` if successful
     * @param context [Context] The application context
     * @param entrypoint [FxAEntryPoint] The Firefox Accounts feature/entrypoint that is launching
     * authentication
     * @param scopes [Set<String>] The oAuth scopes being requested
     */
    fun beginAuthentication(
        context: Context,
        entrypoint: FxAEntryPoint,
        scopes: Set<String> = emptySet(),
    ) {
        beginAuthenticationAsync(context) {
            accountManager.beginAuthentication(entrypoint = entrypoint, authScopes = scopes)
        }
    }

    /**
     * Begins Pairing authentication, launching `onBeginAuthentication` if successful
     * @param context [Context] The application context
     * @param pairingUrl [String] The pairing URL retrieved from the QR scanner
     * @param entrypoint [FxAEntryPoint] The Firefox Accounts feature/entrypoint that is launching
     * @param scopes [Set<String>] The oAuth scopes being requested
     * authentication
     */
    fun beginPairingAuthentication(
        context: Context,
        pairingUrl: String,
        entrypoint: FxAEntryPoint,
        scopes: Set<String> = emptySet(),
    ) {
        beginAuthenticationAsync(context) {
            accountManager.beginAuthentication(pairingUrl, entrypoint = entrypoint, scopes)
        }
    }

    private fun beginAuthenticationAsync(context: Context, beginAuthentication: suspend () -> String?) {
        CoroutineScope(coroutineContext).launch {
            // FIXME return a fallback URL provided by Config...
            // https://github.com/mozilla-mobile/android-components/issues/2496
            val authUrl = beginAuthentication() ?: "https://accounts.firefox.com/signin"

            // TODO
            // We may fail to obtain an authentication URL, for example due to transient network errors.
            // If that happens, open up a fallback URL in order to present some kind of a "no network"
            // UI to the user.
            // It's possible that the underlying problem will go away by the time the tab actually
            // loads, resulting in a confusing experience.

            onBeginAuthentication(context, authUrl)
        }
    }
}
