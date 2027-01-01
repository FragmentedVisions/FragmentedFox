/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.wifi

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.annotation.VisibleForTesting

/**
 * Attaches itself to the [Application] and listens for WIFI available/not available events. This
 * allows calling code to set simpler listeners.
 *
 * Example:
 * ```kotlin
 *  app.components.wifiConnectionListener.addOnWifiConnectedChangedListener { isConnected ->
 *    if (isConnected) {
 *      downloadThing()
 *    }
 *  }
 *  app.components.wifiConnectionListener.start()
 * ```
 */
class WifiConnectionMonitor(app: Application) {
    @VisibleForTesting
    internal val callbacks = mutableListOf<(Boolean) -> Unit>()

    @VisibleForTesting
    internal var connectivityManager = app.getSystemService(Context.CONNECTIVITY_SERVICE) as
        ConnectivityManager

    @VisibleForTesting
    @Volatile
    internal var lastKnownStateWasAvailable: Boolean? = null

    @VisibleForTesting
    @Volatile
    internal var isRegistered = false

    private val activeNetworks = mutableSetOf<Network>()

    @VisibleForTesting
    internal val frameworkListener = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) {
            val stateChangedToLost = synchronized(this@WifiConnectionMonitor) {
                activeNetworks.remove(network)
                val nowAvailable = activeNetworks.isNotEmpty()
                val changed = lastKnownStateWasAvailable != nowAvailable
                lastKnownStateWasAvailable = nowAvailable
                changed && !nowAvailable
            }
            if (stateChangedToLost) {
                notifyListeners(false)
            }
        }

        override fun onAvailable(network: Network) {
            val stateChangedToAvailable = synchronized(this@WifiConnectionMonitor) {
                val wasAvailable = lastKnownStateWasAvailable == true
                activeNetworks.add(network)
                lastKnownStateWasAvailable = true
                !wasAvailable
            }
            if (stateChangedToAvailable) {
                notifyListeners(true)
            }
        }
    }

    internal fun notifyListeners(value: Boolean) {
        val items = synchronized(this) {
            ArrayList(callbacks)
        }
        items.forEach { it(value) }
    }

    /**
     * Attaches the [WifiConnectionMonitor] to the application. After this has been called, callbacks
     * added via [addOnWifiConnectedChangedListener] will be called until either the app exits, or
     * [stop] is called.
     *
     * Any existing callbacks will be called with the current state when this is called.
     */
    fun start() {
        val initialStateToNotify: Boolean?
        synchronized(this) {
            // Framework code throws if a listener is registered twice without unregistering.
            if (isRegistered) return
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()

            try {
                connectivityManager.registerNetworkCallback(request, frameworkListener)
            } catch (_: SecurityException) {
                return
            } catch (_: RuntimeException) {
                return
            }
            isRegistered = true

            // AFAICT, the framework does not send an event when a new NetworkCallback is registered
            // while the WIFI is not connected, so query the active network and push the initial state.
            initialStateToNotify = if (lastKnownStateWasAvailable == null) {
                val activeWifiNetwork = try {
                    connectivityManager.activeNetwork?.takeIf { network ->
                        connectivityManager.getNetworkCapabilities(network)
                            ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                    }
                } catch (_: SecurityException) {
                    null
                } catch (_: RuntimeException) {
                    null
                }
                if (activeWifiNetwork != null) {
                    activeNetworks.add(activeWifiNetwork)
                }
                val activeWifi = activeWifiNetwork != null
                lastKnownStateWasAvailable = activeWifi
                activeWifi
            } else {
                null
            }
        }
        if (initialStateToNotify != null) {
            notifyListeners(initialStateToNotify)
        }
    }

    /**
     * Detatches the [WifiConnectionMonitor] from the app when no listeners remain.
     */
    @Synchronized
    fun stop() {
        // Framework code will throw if an unregistered listener attempts to unregister.
        if (!isRegistered || callbacks.isNotEmpty()) return
        try {
            connectivityManager.unregisterNetworkCallback(frameworkListener)
        } catch (_: IllegalArgumentException) {
            // Callback was already unregistered by the system.
        }
        activeNetworks.clear()
        isRegistered = false
        lastKnownStateWasAvailable = null
    }

    /**
     * Adds [onWifiChanged] to a list of listeners that will be called whenever WIFI connects or
     * disconnects.
     *
     * If [onWifiChanged] is successfully added (i.e., it is a new listener), it will be immediately
     * called with the last known state.
     */
    fun addOnWifiConnectedChangedListener(onWifiChanged: (Boolean) -> Unit) {
        val lastKnownState: Boolean?
        val added: Boolean
        synchronized(this) {
            lastKnownState = lastKnownStateWasAvailable
            added = if (!callbacks.contains(onWifiChanged)) {
                callbacks.add(onWifiChanged)
            } else {
                false
            }
        }
        if (added && lastKnownState != null) {
            onWifiChanged(lastKnownState)
        }
    }

    /**
     * Removes [onWifiChanged] from the list of listeners to be called whenever WIFI connects or
     * disconnects.
     */
    @Synchronized
    fun removeOnWifiConnectedChangedListener(onWifiChanged: (Boolean) -> Unit) {
        callbacks.remove(onWifiChanged)
    }
}
