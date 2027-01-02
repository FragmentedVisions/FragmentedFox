/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.trackingprotection

import android.content.ActivityNotFoundException
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import androidx.fragment.compose.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.components.concept.engine.content.blocking.TrackingProtectionException
import org.mozilla.fenix.R
import org.mozilla.fenix.e2e.SystemInsetsPaddedFragment
import org.mozilla.fenix.ext.requireComponents
import org.mozilla.fenix.ext.showToolbar
import org.mozilla.fenix.theme.FirefoxTheme
import org.mozilla.fenix.trackingprotection.adaptive.AdaptiveTrackerBlockerStorage
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * Fragment hosting GhostVision settings, learned rules, custom overrides, and backup import/export.
 */
internal class AdaptiveTrackerBlockerFragment : Fragment(), SystemInsetsPaddedFragment {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ) = content {
        val blocker = requireComponents.core.adaptiveTrackerBlocker
        val settings = requireComponents.settings
        val state by blocker.state.collectAsState()
        val activityLog by blocker.activityLog.collectAsState()
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val snackbarHostState = remember { SnackbarHostState() }
        var pendingImportJson by remember { mutableStateOf<String?>(null) }

        var ghostEngineEnabled by remember { mutableStateOf(settings.shouldUseTrackingProtection) }
        var cookieIsolation by remember { mutableStateOf(settings.ghostEngineCookieIsolation) }
        var fingerprinting by remember { mutableStateOf(settings.ghostEngineFingerprintingProtection) }
        var bounceTracking by remember { mutableStateOf(settings.ghostEngineBounceTrackingProtection) }
        var cookieBannerReject by remember { mutableStateOf(settings.ghostEngineCookieBannerReject) }
        var gpc by remember { mutableStateOf(settings.shouldEnableGlobalPrivacyControl) }
        var fppExemptSites by remember { mutableStateOf(settings.ghostEngineFppExemptSites) }
        var geckoExceptions by remember { mutableStateOf<List<TrackingProtectionException>>(emptyList()) }

        LaunchedEffect(Unit) {
            if (blocker.state.value.enabled != settings.shouldUseTrackingProtection) {
                blocker.setEnabled(settings.shouldUseTrackingProtection)
            }
            requireComponents.useCases.trackingProtectionUseCases.fetchExceptions { exceptions ->
                geckoExceptions = exceptions
            }
        }

        val mergedSiteExceptions = remember(state.siteExceptions, geckoExceptions) {
            val geckoHosts = geckoExceptions.mapNotNull { exception ->
                AdaptiveTrackerBlockerStorage.extractDomain(exception.url).takeIf { it.isNotEmpty() }
            }
            state.siteExceptions + geckoHosts
        }

        val applyGhostEngine: (Boolean) -> Unit = { reload ->
            val policy = requireComponents.core.trackingProtectionPolicyFactory.createTrackingProtectionPolicy()
            requireComponents.useCases.settingsUseCases.updateTrackingProtection(policy)
            requireComponents.core.engine.settings.fingerprintingProtection =
                settings.fingerprintingProtectionEnabled
            requireComponents.core.engine.settings.fingerprintingProtectionPrivateBrowsing =
                settings.fingerprintingProtectionPrivateBrowsingEnabled
            requireComponents.core.engine.settings.baselineFingerprintingProtection =
                settings.fingerprintingProtectionEnabled
            requireComponents.core.engine.settings.cookieBannerHandlingMode =
                settings.getCookieBannerHandling()
            requireComponents.core.engine.settings.cookieBannerHandlingModePrivateBrowsing =
                settings.getCookieBannerHandlingPrivateMode()
            requireComponents.core.engine.settings.globalPrivacyControlEnabled =
                settings.shouldEnableGlobalPrivacyControl
            if (reload) {
                requireComponents.useCases.sessionUseCases.reload.invoke()
            }
        }

        val exportLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        val json = blocker.exportRulesJson()
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                            stream.flush()
                        } != null
                    } catch (_: IOException) {
                        false
                    } catch (_: SecurityException) {
                        false
                    } catch (_: IllegalArgumentException) {
                        false
                    }
                }
                snackbarHostState.showSnackbar(
                    context.getString(
                        if (ok) {
                            R.string.adaptive_tracker_export_success
                        } else {
                            R.string.adaptive_tracker_export_error
                        },
                    ),
                )
            }
        }

        val importLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            val out = ByteArrayOutputStream()
                            val buffer = ByteArray(8 * 1024)
                            val maxAllowed = AdaptiveTrackerBlockerStorage.MAX_IMPORT_BYTES + 1
                            var total = 0
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                total += read
                                if (total >= maxAllowed) {
                                    return@withContext ImportReadOutcome.TooLarge
                                }
                                out.write(buffer, 0, read)
                            }
                            ImportReadOutcome.Success(out.toString(Charsets.UTF_8.name()))
                        } ?: ImportReadOutcome.Error
                    } catch (_: IOException) {
                        ImportReadOutcome.Error
                    } catch (_: SecurityException) {
                        ImportReadOutcome.Error
                    } catch (_: IllegalArgumentException) {
                        ImportReadOutcome.Error
                    }
                }
                when (readResult) {
                    is ImportReadOutcome.Success -> pendingImportJson = readResult.content
                    ImportReadOutcome.TooLarge -> snackbarHostState.showSnackbar(
                        context.getString(R.string.adaptive_tracker_import_too_large),
                    )
                    ImportReadOutcome.Error -> snackbarHostState.showSnackbar(
                        context.getString(R.string.adaptive_tracker_import_error),
                    )
                }
            }
        }

        val runImport: (String, Boolean) -> Unit = { payload, replaceExisting ->
            pendingImportJson = null
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    blocker.importRulesJson(raw = payload, replaceExisting = replaceExisting)
                }
                val message = if (result != null) {
                    context.getString(
                        R.string.adaptive_tracker_import_success,
                        result.learnedCount,
                        result.overridesCount,
                        result.exceptionsCount,
                    )
                } else {
                    context.getString(R.string.adaptive_tracker_import_error)
                }
                snackbarHostState.showSnackbar(message)
            }
        }

        val ghostEngineState = GhostEngineState(
            enabled = ghostEngineEnabled,
            cookieIsolation = cookieIsolation,
            fingerprintingProtection = fingerprinting,
            bounceTrackingProtection = bounceTracking,
            cookieBannerReject = cookieBannerReject,
            globalPrivacyControl = gpc,
            webrtcStrictProtection = state.webrtcStrictProtection,
        )

        FirefoxTheme {
            AdaptiveTrackerBlockerScreen(
                state = state,
                ghostEngineState = ghostEngineState,
                siteExceptions = mergedSiteExceptions,
                onEnabledChange = { enabled ->
                    settings.shouldUseTrackingProtection = enabled
                    ghostEngineEnabled = enabled
                    blocker.setEnabled(enabled)
                    applyGhostEngine(true)
                },
                onCookieIsolationChange = { enabled ->
                    settings.ghostEngineCookieIsolation = enabled
                    cookieIsolation = enabled
                    applyGhostEngine(true)
                },
                onFingerprintingProtectionChange = { enabled ->
                    settings.ghostEngineFingerprintingProtection = enabled
                    fingerprinting = enabled
                    applyGhostEngine(true)
                },
                onBounceTrackingProtectionChange = { enabled ->
                    settings.ghostEngineBounceTrackingProtection = enabled
                    bounceTracking = enabled
                    applyGhostEngine(true)
                },
                onCookieBannerRejectChange = { enabled ->
                    settings.ghostEngineCookieBannerReject = enabled
                    cookieBannerReject = enabled
                    applyGhostEngine(true)
                },
                onGlobalPrivacyControlChange = { enabled ->
                    settings.shouldEnableGlobalPrivacyControl = enabled
                    gpc = enabled
                    applyGhostEngine(true)
                },
                onWebrtcStrictProtectionChange = blocker::setWebrtcStrictProtection,
                onLearningEnabledChange = blocker::setLearningEnabled,
                onStrictModeChange = blocker::setStrictMode,
                onStripLinkTrackersChange = blocker::setStripLinkTrackers,
                onCnameUncloakingChange = blocker::setCnameUncloaking,
                onUseSurrogatesChange = blocker::setUseSurrogates,
                onStripFirstPartyCookiesChange = blocker::setStripFirstPartyTrackingCookies,
                onBlockThirdPartyBeaconsChange = blocker::setBlockThirdPartyBeacons,
                onStripCrossSiteReferrersChange = blocker::setStripCrossSiteReferrers,
                onLockdownModeChange = { active -> blocker.setLockdownMode(active = active, isPrivate = false) },
                onAutoLockdownChange = blocker::setAutoLockdownOnRedShield,
                onRemoveQuarantinedHost = blocker::removeQuarantinedHost,
                onClearQuarantinedHosts = blocker::clearQuarantinedHosts,
                onRemoveCompatibilitySite = { host ->
                    blocker.setSiteCompatibilityMode(host, enabled = false)
                },
                fppExemptSites = fppExemptSites,
                onRemoveFppExemptSite = { domain ->
                    val updated = fppExemptSites - domain
                    settings.ghostEngineFppExemptSites = updated
                    fppExemptSites = updated
                    requireComponents.core.engine.settings.fingerprintingProtectionGranularOverrides =
                        settings.buildFingerprintingGranularOverridesJson()
                },
                onRemoveSiteDomainOverride = blocker::removeSiteDomainOverride,
                onSetOverride = blocker::setUserOverride,
                onSetSiteDomainOverride = blocker::setSiteDomainOverride,
                onRemoveOverride = blocker::removeUserOverride,
                activityLog = activityLog,
                onClearActivityLog = blocker::clearActivityLog,
                onRemoveSiteException = { host ->
                    blocker.setSiteException(host, excepted = false)
                    val matching = geckoExceptions.filter {
                        AdaptiveTrackerBlockerStorage.extractDomain(it.url) == host
                    }
                    if (matching.isNotEmpty()) {
                        geckoExceptions = geckoExceptions.filterNot {
                            AdaptiveTrackerBlockerStorage.extractDomain(it.url) == host
                        }
                        matching.forEach { exception ->
                            requireComponents.useCases.trackingProtectionUseCases.removeException(exception)
                        }
                    }
                },
                onResetLearned = blocker::resetLearnedTrackers,
                onExportRules = {
                    try {
                        exportLauncher.launch(DEFAULT_EXPORT_FILENAME)
                    } catch (_: ActivityNotFoundException) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.adaptive_tracker_export_error),
                            )
                        }
                    }
                },
                onImportRules = {
                    try {
                        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    } catch (_: ActivityNotFoundException) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.adaptive_tracker_import_error),
                            )
                        }
                    }
                },
                snackbarHostState = snackbarHostState,
            )

            pendingImportJson?.let { payload ->
                AlertDialog(
                    onDismissRequest = { pendingImportJson = null },
                    title = {
                        Text(stringResource(R.string.adaptive_tracker_import_title))
                    },
                    text = {
                        Text(stringResource(R.string.adaptive_tracker_import_message))
                    },
                    dismissButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { pendingImportJson = null }) {
                                Text(stringResource(R.string.adaptive_tracker_cancel))
                            }
                            TextButton(onClick = { runImport(payload, true) }) {
                                Text(
                                    text = stringResource(R.string.adaptive_tracker_import_replace),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { runImport(payload, false) }) {
                            Text(stringResource(R.string.adaptive_tracker_import_merge))
                        }
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        showToolbar(getString(R.string.adaptive_tracker_title))
    }

    private sealed class ImportReadOutcome {
        data class Success(val content: String) : ImportReadOutcome()
        data object TooLarge : ImportReadOutcome()
        data object Error : ImportReadOutcome()
    }

    companion object {
        private const val DEFAULT_EXPORT_FILENAME = "ghostvision-rules.json"
    }
}
