/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.address

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.compose.content
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.components.lib.state.ext.consumeFrom
import mozilla.components.lib.state.ext.observeAsComposableState
import mozilla.components.lib.state.helpers.StoreProvider.Companion.storeProvider
import mozilla.telemetry.glean.private.NoExtras
import org.mozilla.fenix.GleanMetrics.Addresses
import org.mozilla.fenix.R
import org.mozilla.fenix.SecureFragment
import org.mozilla.fenix.e2e.SystemInsetsPaddedFragment
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.ext.showToolbar
import org.mozilla.fenix.settings.address.controller.DefaultAddressManagementController
import org.mozilla.fenix.settings.address.interactor.AddressManagementInteractor
import org.mozilla.fenix.settings.address.interactor.DefaultAddressManagementInteractor
import org.mozilla.fenix.settings.address.ui.list.AddressList
import org.mozilla.fenix.settings.autofill.AutofillAction
import org.mozilla.fenix.settings.autofill.AutofillFragmentState
import org.mozilla.fenix.settings.autofill.AutofillFragmentStore
import org.mozilla.fenix.theme.FirefoxTheme

/**
 * Displays a list of saved addresses.
 */
class AddressManagementFragment : SecureFragment(), SystemInsetsPaddedFragment {

    private lateinit var store: AutofillFragmentStore
    private lateinit var interactor: AddressManagementInteractor

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        store = storeProvider.get { restoredState ->
            AutofillFragmentStore(restoredState ?: AutofillFragmentState())
        }

        interactor = DefaultAddressManagementInteractor(
            controller = DefaultAddressManagementController(
                navController = findNavController(),
            ),
        )

        return content {
            FirefoxTheme {
                val addresses = store.observeAsComposableState { state -> state.addresses }

                AddressList(
                    addresses = addresses.value,
                    onAddressClick = {
                        interactor.onSelectAddress(it)
                        Addresses.managementAddressTapped.record(NoExtras())
                    },
                    onAddAddressButtonClick = {
                        interactor.onAddAddressButtonClick()
                        Addresses.managementAddTapped.record(NoExtras())
                    },
                )
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        loadAddresses()
        consumeFrom(store) { state ->
            if (!state.isLoading && state.addresses.isEmpty()) {
                findNavController().popBackStack()
                return@consumeFrom
            }
        }
    }

    override fun onResume() {
        super.onResume()
        showToolbar(getString(R.string.addresses_manage_addresses))
    }

    /**
     * Fetches all the addresses from the autofill storage and updates the
     * [AutofillFragmentStore] with the list of addresses.
     */
    private fun loadAddresses() {
        val autofillStorage = context?.components?.core?.autofillStorage ?: return
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val addresses = try {
                autofillStorage.getAllAddresses()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }

            withContext(Dispatchers.Main) {
                store.dispatch(AutofillAction.UpdateAddresses(addresses))
            }
        }
    }
}
