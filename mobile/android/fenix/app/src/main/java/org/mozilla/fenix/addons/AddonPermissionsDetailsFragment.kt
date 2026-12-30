/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.addons

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.fragment.app.Fragment
import androidx.fragment.compose.content
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import mozilla.components.feature.addons.Addon
import mozilla.components.feature.addons.Addon.Companion.isAllURLsPermission
import mozilla.components.feature.addons.ui.translateName
import org.mozilla.fenix.addons.ui.AddonPermissionsScreen
import org.mozilla.fenix.e2e.SystemInsetsPaddedFragment
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.ext.openToBrowser
import org.mozilla.fenix.ext.requireComponents
import org.mozilla.fenix.ext.showToolbar
import org.mozilla.fenix.settings.SupportUtils
import org.mozilla.fenix.theme.FirefoxTheme

/**
 * Optional [Addon.Permission.name] lists for requesting permission updates for an [Addon].
 */
data class AddonPermissionsUpdateRequest(
    val optionalPermissions: List<String> = emptyList(),
    val originPermissions: List<String> = emptyList(),
    val dataCollectionPermissions: List<String> = emptyList(),
)

/**
 * A fragment to show and allow a user to change permissions for an addon.
 */
class AddonPermissionsDetailsFragment : Fragment(), SystemInsetsPaddedFragment {

    private val args by navArgs<AddonPermissionsDetailsFragmentArgs>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ) = content {
        val currentAddon = rememberSaveable {
            mutableStateOf(args.addon)
        }

        val optionalPermissions = rememberSaveable {
            mutableStateOf(currentAddon.value.translateOptionalPermissions(requireContext()))
        }

        val originPermissions = rememberSaveable {
            mutableStateOf(
                currentAddon.value.optionalOrigins
                    .map {
                        Addon.LocalizedPermission(it.name, it)
                    },
            )
        }

        val optionalDataCollectionPermissions = rememberSaveable {
            mutableStateOf(currentAddon.value.translateOptionalDataCollectionPermissions(requireContext()))
        }

        // Note: Even if <all_urls> is in optionalPermissions of the extension manifest, it is found in
        // originPermissions of the Addon
        val allSitesHostPermissionsList = rememberSaveable {
            mutableStateOf(
                currentAddon.value.optionalOrigins.getAllSitesPermissionsList(),
            )
        }

        // Update all of the mutable states when an addon is returned from updating permissions
        val onUpdatePermissionsSuccess: (Addon) -> Unit = { updatedAddon ->
            val currentContext = context
            currentAddon.value = updatedAddon
            if (currentContext != null) {
                optionalPermissions.value =
                    updatedAddon.translateOptionalPermissions(currentContext)
                originPermissions.value = updatedAddon.optionalOrigins.map {
                    Addon.LocalizedPermission(it.name, it)
                }
                optionalDataCollectionPermissions.value =
                    updatedAddon.translateOptionalDataCollectionPermissions(currentContext)
                allSitesHostPermissionsList.value =
                    updatedAddon.optionalOrigins.getAllSitesPermissionsList()
            }
        }

        FirefoxTheme {
            AddonPermissionsScreen(
                permissions = currentAddon.value.translatePermissions(requireContext()),
                optionalPermissions = optionalPermissions.value,
                originPermissions = originPermissions.value,
                requiredDataCollectionPermissions = currentAddon.value.translateRequiredDataCollectionPermissions(
                    requireContext(),
                ),
                hasNoneDataCollection = currentAddon.value.requiredDataCollectionPermissions.size == 1 &&
                    currentAddon.value.requiredDataCollectionPermissions.contains("none"),
                optionalDataCollectionPermissions = optionalDataCollectionPermissions.value,
                isAllSitesSwitchVisible = allSitesHostPermissionsList.value.isNotEmpty(),
                isAllSitesEnabled = allSitesHostPermissionsList.value.isNotEmpty() &&
                    allSitesHostPermissionsList.value.all { it.granted },
                onAddOptionalPermissions = { permissionRequest ->
                    addOptionalPermissions(currentAddon.value, permissionRequest, onUpdatePermissionsSuccess)
                },
                onRemoveOptionalPermissions = { permissionRequest ->
                    removeOptionalPermission(currentAddon.value, permissionRequest, onUpdatePermissionsSuccess)
                },
                onAddAllSitesPermissions = {
                    addOptionalPermissions(
                        currentAddon.value,
                        AddonPermissionsUpdateRequest(
                            originPermissions = allSitesHostPermissionsList.value.map { it.name },
                        ),
                        onUpdatePermissionsSuccess,
                    )
                },
                onRemoveAllSitesPermissions = {
                    removeOptionalPermission(
                        currentAddon.value,
                        AddonPermissionsUpdateRequest(
                            originPermissions = allSitesHostPermissionsList.value.map { it.name },
                        ),
                        onUpdatePermissionsSuccess,
                    )
                },
                onLearnMoreClick = { learnMoreUrl ->
                    openWebsite(learnMoreUrl)
                },
                learnMoreUrl = learnMoreUrl(requireContext()),
            )
        }
    }

    private fun learnMoreUrl(context: Context) = SupportUtils.getSumoURLForTopic(
        context,
        SupportUtils.SumoTopic.MANAGE_OPTIONAL_EXTENSION_PERMISSIONS,
    )

    private fun addOptionalPermissions(
        addon: Addon,
        addPermissionsRequest: AddonPermissionsUpdateRequest,
        onUpdatePermissionsSuccess: (Addon) -> Unit,
    ) {
        requireContext().components.addonManager.addOptionalPermission(
            addon,
            addPermissionsRequest.optionalPermissions,
            addPermissionsRequest.originPermissions,
            addPermissionsRequest.dataCollectionPermissions,
            onSuccess = {
                onUpdatePermissionsSuccess(it)
            },
            onError = {
                // No-Op
            },
        )
    }

    private fun removeOptionalPermission(
        addon: Addon,
        removePermissionsRequest: AddonPermissionsUpdateRequest,
        onUpdatePermissionsSuccess: (Addon) -> Unit,
    ) {
        requireContext().components.addonManager.removeOptionalPermission(
            addon,
            removePermissionsRequest.optionalPermissions,
            removePermissionsRequest.originPermissions,
            removePermissionsRequest.dataCollectionPermissions,
            onSuccess = {
                onUpdatePermissionsSuccess(it)
            },
            onError = {
                // No-Op
            },
        )
    }

    private fun openWebsite(addonSiteUrl: String) {
        findNavController().openToBrowser()
        requireComponents.useCases.fenixBrowserUseCases.loadUrlOrSearch(
            searchTermOrURL = addonSiteUrl,
            newTab = true,
        )
    }

    private fun <T : List<Addon.Permission>> T.getAllSitesPermissionsList(): List<Addon.Permission> {
        return this.mapNotNull {
            if (it.isAllURLsPermission()) {
                it
            } else {
                null
            }
        }
    }

    override fun onResume() {
        super.onResume()
        context?.let {
            showToolbar(title = args.addon.translateName(it))
        }
    }
}
