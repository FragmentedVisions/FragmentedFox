/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix

import android.content.Context
import android.net.ConnectivityManager
import androidx.annotation.VisibleForTesting
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.components.browser.errorpages.ErrorPages
import mozilla.components.browser.errorpages.ErrorType
import mozilla.components.browser.state.action.ContentAction
import mozilla.components.browser.state.selector.findTabOrCustomTab
import mozilla.components.browser.state.state.SecurityInfo
import mozilla.components.concept.engine.Engine
import mozilla.components.concept.engine.EngineSession
import mozilla.components.concept.engine.request.RequestInterceptor
import mozilla.components.concept.engine.utils.ABOUT_HOME_URL
import mozilla.components.support.ktx.kotlin.isContentUrl
import org.mozilla.fenix.GleanMetrics.ErrorPage
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.ext.isOnline
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

data class SecurityBlockedEvent(
    val sessionId: String?,
    val url: String,
    val errorType: ErrorType,
)

class AppRequestInterceptor(
    private val context: Context,
    private val isPrivateForSession: (EngineSession) -> Boolean = { false },
) : RequestInterceptor {

    private var navController: WeakReference<NavController>? = null
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val blockedSessions = ConcurrentHashMap<String, String>()
    private val upgradedHttpHosts = ConcurrentHashMap<String, Long>()
    private val _securityBlockedEvents = MutableSharedFlow<SecurityBlockedEvent>(extraBufferCapacity = 4)
    val securityBlockedEvents: SharedFlow<SecurityBlockedEvent> = _securityBlockedEvents.asSharedFlow()

    fun setNavigationController(navController: NavController) {
        this.navController = WeakReference(navController)
    }

    fun isSecurityBlocked(sessionId: String?, url: String?): Boolean =
        sessionId != null && url != null && blockedSessions[sessionId] == url

    fun clearSecurityBlocked(sessionId: String) {
        blockedSessions.remove(sessionId)
    }

    fun buildSecurityBlockedErrorPageUri(
        uri: String?,
        errorType: ErrorType,
        isPrivate: Boolean,
    ): String = ErrorPages.createUrlEncodedErrorPage(
        context = context,
        errorType = errorType,
        uri = uri,
        htmlResource = HIGH_RISK_ERROR_PAGES,
        titleOverride = { type -> getErrorPageTitle(context, type) },
        descriptionOverride = { type -> getErrorPageDescription(context, type) },
        isPrivate = isPrivate,
    )

    fun handleSecurityBlock(
        sessionId: String?,
        uri: String,
        errorType: ErrorType,
    ) {
        if (sessionId != null) {
            blockedSessions[sessionId] = uri
            val host = runCatching { uri.toUri().host.orEmpty() }.getOrDefault("")
            context.components.core.store.dispatch(
                ContentAction.UpdateSecurityInfoAction(
                    sessionId,
                    SecurityInfo.Insecure(host = host, isBlocked = true),
                ),
            )
        }

        cleanupScope.launch {
            wipeSiteData(uri)
        }

        _securityBlockedEvents.tryEmit(SecurityBlockedEvent(sessionId, uri, errorType))
    }

    private suspend fun wipeSiteData(uri: String) {
        val host = runCatching { uri.toUri().host }.getOrNull()?.takeIf { it.isNotBlank() }
        if (host != null) {
            val baseDomain = runCatching {
                context.components.publicSuffixList.getPublicSuffixPlusOne(host).await()
            }.getOrNull() ?: host

            // GeckoView's StorageController requires Main thread.
            withContext(Dispatchers.Main) {
                runCatching {
                    context.components.core.engine.clearData(
                        data = Engine.BrowsingData.all(),
                        host = baseDomain,
                    )
                }
            }

            runCatching {
                val storage = context.components.core.geckoSitePermissionsStorage
                for (isPrivate in listOf(false, true)) {
                    storage.findSitePermissionsBy(host, private = isPrivate)?.let { perms ->
                        storage.remove(perms, private = isPrivate)
                    }
                }
            }
        }

        if (uri.isNotBlank()) {
            runCatching {
                val historyStorage = context.components.core.historyStorage
                historyStorage.deleteVisitsFor(uri)
                historyStorage.deleteHistoryMetadataForUrl(uri)
            }
        }
    }

    override fun interceptsAppInitiatedRequests() = true

    override fun onLoadRequest(
        engineSession: EngineSession,
        uri: String,
        lastUri: String?,
        hasUserGesture: Boolean,
        isSameDomain: Boolean,
        isRedirect: Boolean,
        isDirectNavigation: Boolean,
        isSubframeRequest: Boolean,
    ): RequestInterceptor.InterceptionResponse? {
        if (interceptAboutHomeRequest(uri)) {
            // Let the original request proceed.
            return null
        }

        if (!isSubframeRequest) {
            val tabId = context.components.core.store.state.findTabOrCustomTab(engineSession)?.id
            if (
                tabId != null &&
                blockedSessions[tabId] != uri &&
                !uri.startsWith("resource://android/assets/$HIGH_RISK_ERROR_PAGES")
            ) {
                blockedSessions.remove(tabId)
            }

            if (uri.startsWith("http://", ignoreCase = true)) {
                val httpsOnlyMode = context.components.settings.getHttpsOnlyMode()
                val isPrivate = isPrivateForSession(engineSession)
                val geckoHandlesHttpsOnly =
                    httpsOnlyMode == Engine.HttpsOnlyMode.ENABLED ||
                        (httpsOnlyMode == Engine.HttpsOnlyMode.ENABLED_PRIVATE_ONLY && isPrivate)

                if (!geckoHandlesHttpsOnly) {
                    if (isRedirect && lastUri?.startsWith("https://", ignoreCase = true) == true) {
                        handleSecurityBlock(tabId, uri, ErrorType.ERROR_HTTPS_ONLY)
                        return RequestInterceptor.InterceptionResponse.Deny
                    }
                    val host = runCatching { uri.toUri().host }.getOrNull()
                    if (!host.isNullOrBlank()) {
                        upgradedHttpHosts[host.lowercase()] = System.currentTimeMillis()
                        return RequestInterceptor.InterceptionResponse.Url("https://" + uri.substring(7))
                    }
                }
            }
        }

        val services = context.components.services
        return listOf(
            services.appLinksInterceptor,
        ).firstNotNullOfOrNull {
            it.onLoadRequest(
                engineSession,
                uri,
                lastUri,
                hasUserGesture,
                isSameDomain,
                isRedirect,
                isDirectNavigation,
                isSubframeRequest,
            )
        }
    }

    override fun onErrorRequest(
        session: EngineSession,
        errorType: ErrorType,
        uri: String?,
    ): RequestInterceptor.ErrorResponse {
        var improvedErrorType = improveErrorType(errorType)
        val now = System.currentTimeMillis()
        upgradedHttpHosts.entries.removeIf { now - it.value > HTTP_UPGRADE_WINDOW_MS }
        if (uri != null && improvedErrorType in UPGRADE_FALLBACK_ERRORS) {
            val host = runCatching { uri.toUri().host }.getOrNull()?.lowercase()
            if (host != null) {
                val upgradedAt = upgradedHttpHosts[host]
                if (upgradedAt != null && now - upgradedAt <= HTTP_UPGRADE_WINDOW_MS) {
                    upgradedHttpHosts.remove(host)
                    improvedErrorType = ErrorType.ERROR_HTTPS_ONLY
                }
            }
        }

        if (improvedErrorType in SECURITY_BLOCK_ERROR_TYPES) {
            val tabId = context.components.core.store.state.findTabOrCustomTab(session)?.id
            handleSecurityBlock(tabId, uri.orEmpty(), improvedErrorType)
        }

        val riskLevel = getRiskLevel(improvedErrorType)

        ErrorPage.visitedError.record(ErrorPage.VisitedErrorExtra(improvedErrorType.name))

        // Record additional telemetry for content URI not found
        if (uri?.isContentUrl() == true && improvedErrorType == ErrorType.ERROR_FILE_NOT_FOUND) {
            ErrorPage.visitedError.record(ErrorPage.VisitedErrorExtra(errorType = "ERROR_CONTENT_URI_NOT_FOUND"))
        }

        val isPrivate = isPrivateForSession(session)

        val errorPageUri = ErrorPages.createUrlEncodedErrorPage(
            context = context,
            errorType = improvedErrorType,
            uri = uri,
            htmlResource = riskLevel.htmlRes,
            titleOverride = { type -> getErrorPageTitle(context, type) },
            descriptionOverride = { type -> getErrorPageDescription(context, type) },
            isPrivate = isPrivate,
        )

        return RequestInterceptor.ErrorResponse(errorPageUri)
    }

    /**
     * Intercepts [uri] request to [ABOUT_HOME_URL] and navigates to the homepage.
     *
     * @param uri The URI of the request.
     * @return True if the [uri] request was intercepted and false otherwise.
     */
    private fun interceptAboutHomeRequest(uri: String): Boolean {
        if (uri != ABOUT_HOME_URL) {
            return false
        }

        val currentDestination = navController?.get()?.currentDestination?.id
        if (!listOf(R.id.homeFragment, R.id.onboardingFragment).contains(currentDestination)) {
            navController?.get()?.navigate(NavGraphDirections.actionGlobalHome())
        }

        return true
    }

    /**
     * Where possible, this will make the error type more accurate by including information not
     * available to AC.
     */
    private fun improveErrorType(errorType: ErrorType): ErrorType {
        // This is not an ideal solution. For context, see:
        // https://github.com/mozilla-mobile/android-components/pull/5068#issuecomment-558415367

        return when {
            errorType == ErrorType.ERROR_UNKNOWN_HOST && !isConnected() -> ErrorType.ERROR_NO_INTERNET
            errorType == ErrorType.ERROR_HTTPS_ONLY -> ErrorType.ERROR_HTTPS_ONLY
            else -> errorType
        }
    }

    /**
     * Checks for network availability.
     *
     * */
    @VisibleForTesting
    internal fun isConnected(): Boolean =
        context.getSystemService<ConnectivityManager>()!!.isOnline()

    private fun getRiskLevel(errorType: ErrorType): RiskLevel = when (errorType) {
        ErrorType.UNKNOWN,
        ErrorType.ERROR_NET_INTERRUPT,
        ErrorType.ERROR_NET_TIMEOUT,
        ErrorType.ERROR_CONNECTION_REFUSED,
        ErrorType.ERROR_UNKNOWN_SOCKET_TYPE,
        ErrorType.ERROR_REDIRECT_LOOP,
        ErrorType.ERROR_OFFLINE,
        ErrorType.ERROR_NET_RESET,
        ErrorType.ERROR_UNSAFE_CONTENT_TYPE,
        ErrorType.ERROR_CORRUPTED_CONTENT,
        ErrorType.ERROR_CONTENT_CRASHED,
        ErrorType.ERROR_INVALID_CONTENT_ENCODING,
        ErrorType.ERROR_UNKNOWN_HOST,
        ErrorType.ERROR_MALFORMED_URI,
        ErrorType.ERROR_FILE_NOT_FOUND,
        ErrorType.ERROR_FILE_ACCESS_DENIED,
        ErrorType.ERROR_PROXY_CONNECTION_REFUSED,
        ErrorType.ERROR_UNKNOWN_PROXY_HOST,
        ErrorType.ERROR_NO_INTERNET,
        ErrorType.ERROR_UNKNOWN_PROTOCOL,
        -> RiskLevel.Low

        ErrorType.ERROR_PORT_BLOCKED,
        -> RiskLevel.Medium

        ErrorType.ERROR_HTTPS_ONLY,
        ErrorType.ERROR_BAD_HSTS_CERT,
        ErrorType.ERROR_SECURITY_BAD_CERT,
        ErrorType.ERROR_SECURITY_SSL,
        ErrorType.ERROR_SAFEBROWSING_HARMFUL_URI,
        ErrorType.ERROR_SAFEBROWSING_MALWARE_URI,
        ErrorType.ERROR_SAFEBROWSING_PHISHING_URI,
        ErrorType.ERROR_SAFEBROWSING_UNWANTED_URI,
        ErrorType.ERROR_HARMFULADDON_URI,
        -> RiskLevel.High
    }

    private fun getErrorPageTitle(context: Context, type: ErrorType): String? {
        return when (type) {
            in SECURITY_BLOCK_ERROR_TYPES -> context.getString(R.string.errorpage_security_blocked_title)
            // Returning `null` will let the component use its default title for this error type
            else -> null
        }
    }

    private fun getErrorPageDescription(context: Context, type: ErrorType): String? {
        return when (type) {
            in SECURITY_BLOCK_ERROR_TYPES ->
                context.getString(
                    R.string.errorpage_security_blocked_message,
                    context.getString(R.string.app_name),
                )
            // Returning `null` will let the component use its default description for this error type
            else -> null
        }
    }

    internal enum class RiskLevel(val htmlRes: String) {
        Low(LOW_AND_MEDIUM_RISK_ERROR_PAGES),
        Medium(LOW_AND_MEDIUM_RISK_ERROR_PAGES),
        High(HIGH_RISK_ERROR_PAGES),
    }

    companion object {
        internal const val LOW_AND_MEDIUM_RISK_ERROR_PAGES = "low_and_medium_risk_error_pages.html"
        internal const val HIGH_RISK_ERROR_PAGES = "high_risk_error_pages.html"
        private const val HTTP_UPGRADE_WINDOW_MS = 15_000L

        internal val SECURITY_BLOCK_ERROR_TYPES = setOf(
            ErrorType.ERROR_HTTPS_ONLY,
            ErrorType.ERROR_SECURITY_BAD_CERT,
            ErrorType.ERROR_SECURITY_SSL,
            ErrorType.ERROR_BAD_HSTS_CERT,
            ErrorType.ERROR_SAFEBROWSING_HARMFUL_URI,
            ErrorType.ERROR_SAFEBROWSING_MALWARE_URI,
            ErrorType.ERROR_SAFEBROWSING_PHISHING_URI,
            ErrorType.ERROR_SAFEBROWSING_UNWANTED_URI,
            ErrorType.ERROR_HARMFULADDON_URI,
        )

        private val UPGRADE_FALLBACK_ERRORS = setOf(
            ErrorType.ERROR_CONNECTION_REFUSED,
            ErrorType.ERROR_NET_TIMEOUT,
            ErrorType.ERROR_NET_RESET,
            ErrorType.ERROR_NET_INTERRUPT,
            ErrorType.ERROR_PORT_BLOCKED,
        )
    }
}
