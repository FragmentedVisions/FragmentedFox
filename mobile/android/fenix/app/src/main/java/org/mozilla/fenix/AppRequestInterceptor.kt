/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix

import android.content.Context
import android.net.ConnectivityManager
import android.text.TextUtils
import androidx.annotation.VisibleForTesting
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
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
import mozilla.components.support.ktx.kotlin.getOrigin
import mozilla.components.support.ktx.kotlin.isContentUrl
import org.mozilla.fenix.GleanMetrics.ErrorPage
import org.mozilla.fenix.components.toolbar.errorTypeSecurityReasonResId
import org.mozilla.fenix.components.toolbar.isLocalNetworkHost
import org.mozilla.fenix.components.toolbar.isLocalNetworkUrl
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.ext.isOnline
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class SecurityBlockedEvent(
    val sessionId: String?,
    val url: String,
    val errorType: ErrorType,
    val reasons: List<String> = emptyList(),
)

class AppRequestInterceptor(
    private val context: Context,
    private val isPrivateForSession: (EngineSession) -> Boolean = { false },
) : RequestInterceptor {

    private var navController: WeakReference<NavController>? = null
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val blockedSessions = ConcurrentHashMap<String, String>()
    private val blockedSessionReasons = ConcurrentHashMap<String, List<String>>()
    private val httpsOnlyWarningSessions = ConcurrentHashMap<String, String>()
    private val sessionBlockedHosts = ConcurrentHashMap<String, List<String>>()
    private val privateSessionBlockedHosts = ConcurrentHashMap<String, List<String>>()
    private val versionCounter = AtomicInteger(0)
    private val _stateVersion = MutableStateFlow(0)
    val stateVersion: StateFlow<Int> = _stateVersion.asStateFlow()
    private val _securityBlockedEvents = MutableSharedFlow<SecurityBlockedEvent>(extraBufferCapacity = 4)
    val securityBlockedEvents: SharedFlow<SecurityBlockedEvent> = _securityBlockedEvents.asSharedFlow()

    private fun bumpStateVersion() {
        _stateVersion.value = versionCounter.incrementAndGet()
    }

    private fun stripHttpScheme(url: String): String = when {
        url.startsWith("https://", ignoreCase = true) -> url.substring("https://".length)
        url.startsWith("http://", ignoreCase = true) -> url.substring("http://".length)
        else -> url
    }

    private fun isSameUrlIgnoringHttpScheme(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return a == b || stripHttpScheme(a).equals(stripHttpScheme(b), ignoreCase = false)
    }

    fun setNavigationController(navController: NavController) {
        this.navController = WeakReference(navController)
    }

    fun isSecurityBlocked(sessionId: String?, url: String?): Boolean {
        if (sessionId == null || url == null) {
            return false
        }
        val blockedUrl = blockedSessions[sessionId] ?: return false
        return blockedUrl == url || url.startsWith("resource://android/assets/$HIGH_RISK_ERROR_PAGES")
    }

    fun isHttpsOnlyWarning(sessionId: String?, url: String?): Boolean {
        if (sessionId == null || url == null) {
            return false
        }
        val warningUrl = httpsOnlyWarningSessions[sessionId] ?: return false
        return isSameUrlIgnoringHttpScheme(warningUrl, url) ||
            (
                url.startsWith("resource://android/assets/$LOW_AND_MEDIUM_RISK_ERROR_PAGES") &&
                    url.contains("ERROR_HTTPS_ONLY")
                )
    }

    fun clearHttpsOnlyWarning(sessionId: String) {
        if (httpsOnlyWarningSessions.remove(sessionId) != null) {
            bumpStateVersion()
        }
    }

    fun clearPrivateBlockedHosts() {
        if (privateSessionBlockedHosts.isNotEmpty()) {
            privateSessionBlockedHosts.clear()
            bumpStateVersion()
        }
        context.components.core.adaptiveTrackerBlocker.clearPrivateEvents()
    }

    fun pruneClosedSessions(activeSessionIds: Set<String>, hasPrivateSessions: Boolean) {
        var changed = false
        val removedBlockedIds = mutableListOf<String>()
        val blockedIter = blockedSessions.keys.iterator()
        while (blockedIter.hasNext()) {
            val id = blockedIter.next()
            if (id !in activeSessionIds) {
                blockedIter.remove()
                blockedSessionReasons.remove(id)
                removedBlockedIds.add(id)
                changed = true
            }
        }
        val warningIter = httpsOnlyWarningSessions.keys.iterator()
        while (warningIter.hasNext()) {
            val id = warningIter.next()
            if (id !in activeSessionIds) {
                warningIter.remove()
                changed = true
            }
        }
        if (!hasPrivateSessions && privateSessionBlockedHosts.isNotEmpty()) {
            privateSessionBlockedHosts.clear()
            changed = true
        }
        if (changed) {
            bumpStateVersion()
        }
        if (removedBlockedIds.isNotEmpty()) {
            val blocker = context.components.core.adaptiveTrackerBlocker
            for (id in removedBlockedIds) {
                blocker.releaseAutoLockdownForSession(id)
            }
        }
    }

    fun hasBlockedSession(sessionId: String?): Boolean =
        sessionId != null && blockedSessions.containsKey(sessionId)

    fun getBlockedReasons(sessionId: String?, url: String?, isPrivate: Boolean = false): List<String> {
        if (sessionId != null && isSecurityBlocked(sessionId, url)) {
            return blockedSessionReasons[sessionId].orEmpty()
        }
        val host = url?.let { runCatching { it.toUri().host }.getOrNull()?.lowercase() } ?: return emptyList()
        return if (isPrivate) {
            privateSessionBlockedHosts[host] ?: sessionBlockedHosts[host].orEmpty()
        } else {
            sessionBlockedHosts[host].orEmpty()
        }
    }

    fun clearSecurityBlocked(sessionId: String) {
        val removedUrl = blockedSessions.remove(sessionId)
        val removedReasons = blockedSessionReasons.remove(sessionId)
        if (removedUrl != null || removedReasons != null) {
            bumpStateVersion()
            context.components.core.adaptiveTrackerBlocker.releaseAutoLockdownForSession(sessionId)
        }
    }

    fun buildSecurityBlockedErrorPageUri(
        uri: String?,
        errorType: ErrorType,
        isPrivate: Boolean,
        reasons: List<String> = emptyList(),
    ): String = ErrorPages.createUrlEncodedErrorPage(
        context = context,
        errorType = errorType,
        uri = uri,
        htmlResource = HIGH_RISK_ERROR_PAGES,
        titleOverride = { type -> getErrorPageTitle(context, type) },
        descriptionOverride = { type -> getErrorPageDescription(context, type, reasons) },
        isPrivate = isPrivate,
    )

    fun handleSecurityBlock(
        sessionId: String?,
        uri: String,
        errorType: ErrorType,
        reasons: List<String> = emptyList(),
        isPrivate: Boolean = false,
    ) {
        if (uri.isBlank() || isLocalNetworkUrl(uri)) {
            return
        }

        val resolvedReasons = reasons.ifEmpty {
            listOf(context.getString(errorTypeSecurityReasonResId(errorType)))
        }
        val host = runCatching { uri.toUri().host }.getOrNull()?.lowercase()?.takeIf { it.isNotBlank() }

        if (sessionId != null) {
            httpsOnlyWarningSessions.remove(sessionId)
            blockedSessions[sessionId] = uri
            blockedSessionReasons[sessionId] = resolvedReasons
            bumpStateVersion()
            context.components.core.store.dispatch(
                ContentAction.UpdateSecurityInfoAction(
                    sessionId,
                    SecurityInfo.Insecure(host = host.orEmpty(), isBlocked = true),
                ),
            )
        }

        if (host != null && !isLocalNetworkHost(host)) {
            if (isPrivate) {
                privateSessionBlockedHosts[host] = resolvedReasons
            } else {
                sessionBlockedHosts[host] = resolvedReasons
            }
            context.components.core.adaptiveTrackerBlocker.onRedShieldTriggered(
                host = host,
                isPrivate = isPrivate,
                sessionId = sessionId,
            )
        }

        cleanupScope.launch {
            wipeSiteData(uri, isPrivate = isPrivate)
        }

        _securityBlockedEvents.tryEmit(SecurityBlockedEvent(sessionId, uri, errorType, resolvedReasons))
    }

    private suspend fun wipeSiteData(uri: String, isPrivate: Boolean) {
        val host = runCatching { uri.toUri().host }.getOrNull()?.lowercase()?.takeIf { it.isNotBlank() }
        val baseDomain = if (host != null) {
            runCatching {
                context.components.publicSuffixList.getPublicSuffixPlusOne(host).await()
            }.getOrNull()?.lowercase() ?: host
        } else {
            null
        }

        if (host != null && baseDomain != null) {
            // GeckoView's StorageController requires Main thread.
            withContext(Dispatchers.Main) {
                runCatching {
                    context.components.core.engine.clearData(
                        data = Engine.BrowsingData.select(
                            Engine.BrowsingData.AUTH_SESSIONS,
                            Engine.BrowsingData.ALL_SITE_DATA,
                        ),
                        host = baseDomain,
                    )
                }
            }

            runCatching {
                val storage = context.components.core.geckoSitePermissionsStorage
                val origins = buildSet {
                    uri.getOrigin()?.let(::add)
                    add(host)
                    add(baseDomain)
                }
                val scopes = if (isPrivate) listOf(true) else listOf(false, true)
                for (origin in origins) {
                    for (privateMode in scopes) {
                        storage.findSitePermissionsBy(origin, private = privateMode)?.let { perms ->
                            storage.remove(perms, private = privateMode)
                        }
                    }
                }
            }
        }

        if (!isPrivate) {
            runCatching {
                val historyStorage = context.components.core.historyStorage
                val urlsToDelete = mutableSetOf<String>()
                if (uri.isNotBlank()) {
                    urlsToDelete.add(uri)
                }
                if (host != null && baseDomain != null) {
                    val suggestions = historyStorage.getSuggestions(baseDomain, HISTORY_CLEANUP_LIMIT)
                    for (result in suggestions) {
                        val urlHost = runCatching { result.url.toUri().host }.getOrNull()?.lowercase()
                        if (
                            urlHost != null &&
                            (urlHost == host || urlHost == baseDomain || urlHost.endsWith(".$baseDomain"))
                        ) {
                            urlsToDelete.add(result.url)
                        }
                    }
                }
                for (url in urlsToDelete) {
                    historyStorage.deleteVisitsFor(url)
                    historyStorage.deleteHistoryMetadataForUrl(url)
                }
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
            val isPrivate = isPrivateForSession(engineSession)
            val tabId = context.components.core.store.state.findTabOrCustomTab(engineSession)?.id
            if (uri.startsWith("http://", ignoreCase = true) || uri.startsWith("https://", ignoreCase = true)) {
                val host = runCatching { uri.toUri().host }.getOrNull()?.lowercase()
                val priorReasons = if (host != null && !isLocalNetworkHost(host)) {
                    if (isPrivate) {
                        privateSessionBlockedHosts[host] ?: sessionBlockedHosts[host]
                    } else {
                        sessionBlockedHosts[host]
                    }
                } else {
                    null
                }
                if (priorReasons != null) {
                    handleSecurityBlock(tabId, uri, ErrorType.ERROR_SECURITY_SSL, priorReasons, isPrivate = isPrivate)
                    return RequestInterceptor.InterceptionResponse.Url(
                        buildSecurityBlockedErrorPageUri(
                            uri = uri,
                            errorType = ErrorType.ERROR_SECURITY_SSL,
                            isPrivate = isPrivate,
                            reasons = priorReasons,
                        ),
                    )
                }
            }

            if (
                tabId != null &&
                blockedSessions[tabId] != uri &&
                !uri.startsWith("resource://android/assets/$HIGH_RISK_ERROR_PAGES")
            ) {
                clearSecurityBlocked(tabId)
            }
            val currentWarningUrl = tabId?.let { httpsOnlyWarningSessions[it] }
            if (
                tabId != null &&
                currentWarningUrl != null &&
                !isSameUrlIgnoringHttpScheme(currentWarningUrl, uri) &&
                !uri.startsWith("resource://android/assets/$LOW_AND_MEDIUM_RISK_ERROR_PAGES")
            ) {
                clearHttpsOnlyWarning(tabId)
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
        val improvedErrorType = improveErrorType(errorType)
        val isLocalNetwork = isLocalNetworkUrl(uri)
        val isSecurityBlock = improvedErrorType in SECURITY_BLOCK_ERROR_TYPES && !isLocalNetwork

        ErrorPage.visitedError.record(ErrorPage.VisitedErrorExtra(improvedErrorType.name))

        // Record additional telemetry for content URI not found
        if (uri?.isContentUrl() == true && improvedErrorType == ErrorType.ERROR_FILE_NOT_FOUND) {
            ErrorPage.visitedError.record(ErrorPage.VisitedErrorExtra(errorType = "ERROR_CONTENT_URI_NOT_FOUND"))
        }

        val isPrivate = isPrivateForSession(session)
        val tabId = context.components.core.store.state.findTabOrCustomTab(session)?.id

        if (improvedErrorType == ErrorType.ERROR_HTTPS_ONLY && tabId != null) {
            if (!uri.isNullOrBlank()) {
                httpsOnlyWarningSessions[tabId] = uri
                bumpStateVersion()
            }
            val host = uri?.let { runCatching { it.toUri().host }.getOrNull()?.lowercase() }.orEmpty()
            context.components.core.store.dispatch(
                ContentAction.UpdateSecurityInfoAction(
                    tabId,
                    SecurityInfo.Insecure(host = host),
                ),
            )
        } else if (tabId != null) {
            clearHttpsOnlyWarning(tabId)
        }

        if (isSecurityBlock) {
            val reasons = listOf(context.getString(errorTypeSecurityReasonResId(improvedErrorType)))
            if (!uri.isNullOrBlank()) {
                handleSecurityBlock(tabId, uri, improvedErrorType, reasons, isPrivate = isPrivate)
            }
            return RequestInterceptor.ErrorResponse(
                buildSecurityBlockedErrorPageUri(
                    uri = uri,
                    errorType = improvedErrorType,
                    isPrivate = isPrivate,
                    reasons = reasons,
                ),
            )
        }

        val riskLevel = if (isLocalNetwork && improvedErrorType in SECURITY_BLOCK_ERROR_TYPES) {
            RiskLevel.Low
        } else {
            getRiskLevel(improvedErrorType)
        }

        val errorPageUri = ErrorPages.createUrlEncodedErrorPage(
            context = context,
            errorType = improvedErrorType,
            uri = uri,
            htmlResource = riskLevel.htmlRes,
            titleOverride = { type ->
                if (isLocalNetwork && type in SECURITY_BLOCK_ERROR_TYPES) null else getErrorPageTitle(context, type)
            },
            descriptionOverride = { type ->
                if (isLocalNetwork && type in SECURITY_BLOCK_ERROR_TYPES) {
                    null
                } else {
                    getErrorPageDescription(context, type)
                }
            },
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
            else -> errorType
        }
    }

    /**
     * Checks for network availability.
     *
     * */
    @VisibleForTesting
    internal fun isConnected(): Boolean =
        context.getSystemService<ConnectivityManager>()?.isOnline() == true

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
        ErrorType.ERROR_HTTPS_ONLY,
        ErrorType.ERROR_UNKNOWN_PROTOCOL,
        -> RiskLevel.Low

        ErrorType.ERROR_PORT_BLOCKED,
        -> RiskLevel.Medium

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
            ErrorType.ERROR_HTTPS_ONLY -> context.getString(R.string.errorpage_httpsonly_title)
            in SECURITY_BLOCK_ERROR_TYPES -> context.getString(R.string.errorpage_security_blocked_title)
            // Returning `null` will let the component use its default title for this error type
            else -> null
        }
    }

    private fun getErrorPageDescription(
        context: Context,
        type: ErrorType,
        reasons: List<String> = emptyList(),
    ): String? {
        return when (type) {
            ErrorType.ERROR_HTTPS_ONLY ->
                context.getString(R.string.errorpage_httpsonly_message_title) +
                    "<br><br>" +
                    context.getString(R.string.errorpage_httpsonly_message_summary)
            in SECURITY_BLOCK_ERROR_TYPES -> {
                val base = context.getString(
                    R.string.errorpage_security_blocked_message,
                    context.getString(R.string.app_name),
                )
                val effectiveReasons = reasons.ifEmpty {
                    listOf(context.getString(errorTypeSecurityReasonResId(type)))
                }
                val header = context.getString(R.string.security_blocked_failed_checks_header)
                val items = effectiveReasons.joinToString("") { "<li>${TextUtils.htmlEncode(it)}</li>" }
                "$base<br><br><strong>${TextUtils.htmlEncode(header)}</strong><ul>$items</ul>"
            }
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
        private const val HISTORY_CLEANUP_LIMIT = 100

        internal val SECURITY_BLOCK_ERROR_TYPES = setOf(
            ErrorType.ERROR_SECURITY_BAD_CERT,
            ErrorType.ERROR_SECURITY_SSL,
            ErrorType.ERROR_BAD_HSTS_CERT,
            ErrorType.ERROR_SAFEBROWSING_HARMFUL_URI,
            ErrorType.ERROR_SAFEBROWSING_MALWARE_URI,
            ErrorType.ERROR_SAFEBROWSING_PHISHING_URI,
            ErrorType.ERROR_SAFEBROWSING_UNWANTED_URI,
            ErrorType.ERROR_HARMFULADDON_URI,
        )
    }
}
