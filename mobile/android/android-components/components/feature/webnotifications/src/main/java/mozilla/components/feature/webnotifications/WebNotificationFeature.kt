/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.webnotifications

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.components.browser.icons.BrowserIcons
import mozilla.components.concept.engine.Engine
import mozilla.components.concept.engine.permission.SitePermissionsStorage
import mozilla.components.concept.engine.webnotifications.WebNotification
import mozilla.components.concept.engine.webnotifications.WebNotificationDelegate
import mozilla.components.support.base.android.NotificationsDelegate
import mozilla.components.support.base.ids.SharedIdsHelper
import mozilla.components.support.base.log.logger.Logger
import mozilla.components.support.ktx.kotlin.getOrigin
import java.util.Collections
import kotlin.coroutines.CoroutineContext

private const val NOTIFICATION_CHANNEL_ID = "mozac.feature.webnotifications.generic.channel"
private const val PENDING_INTENT_TAG = "mozac.feature.webnotifications.generic.pendingintent"
internal const val NOTIFICATION_ID = 1
internal const val PRIVATE_NOTIFICATION_ID = 2

/**
 * Feature implementation for configuring and displaying web notifications to the user.
 *
 * Initialize this feature globally once on app start
 * ```Kotlin
 * WebNotificationFeature(
 *     applicationContext, engine, icons, R.mipmap.ic_launcher, sitePermissionsStorage, BrowserActivity::class.java
 * )
 * ```
 *
 * @param context The application Context.
 * @param engine The browser engine.
 * @param browserIcons The entry point for loading the large icon for the notification.
 * @param smallIcon The small icon for the notification.
 * @param sitePermissionsStorage The storage for checking notification site permissions.
 * @param activityClass The Activity that the notification will launch if user taps on it
 * @param coroutineContext An instance of [CoroutineContext] used for executing async site permission checks.
 */
@Suppress("LongParameterList")
class WebNotificationFeature(
    private val context: Context,
    private val engine: Engine,
    browserIcons: BrowserIcons,
    @DrawableRes smallIcon: Int,
    private val sitePermissionsStorage: SitePermissionsStorage,
    private val activityClass: Class<out Activity>?,
    private val coroutineContext: CoroutineContext = Dispatchers.IO,
    private val notificationsDelegate: NotificationsDelegate,
) : WebNotificationDelegate {
    private val logger = Logger("WebNotificationFeature")
    private val nativeNotificationBridge = NativeNotificationBridge(browserIcons, smallIcon)
    private val scope = CoroutineScope(SupervisorJob() + coroutineContext)
    private val activePrivateTags: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    init {
        try {
            engine.registerWebNotificationDelegate(this)
        } catch (e: UnsupportedOperationException) {
            logger.error("failed to register for web notification delegate", e)
        }
    }

    override fun onShowNotification(
        webNotification: WebNotification,
    ): Deferred<Boolean> {
        val deferred = CompletableDeferred<Boolean>()
        scope.launch {
            var dispatchedToDelegate = false
            try {
                // Only need to check permissions for notifications from web pages. Permissions for
                // web extensions are managed via the extension's manifest and approved by the user
                // upon installation.
                if (!webNotification.triggeredByWebExtension) {
                    val origin = webNotification.sourceUrl?.getOrigin() ?: return@launch
                    val permissions = sitePermissionsStorage.findSitePermissionsBy(
                        origin,
                        private = webNotification.privateBrowsing,
                    )
                        ?: return@launch

                    if (!permissions.notification.isAllowed()) {
                        return@launch
                    }
                }

                val notificationId = if (webNotification.privateBrowsing) {
                    PRIVATE_NOTIFICATION_ID
                } else {
                    NOTIFICATION_ID
                }
                ensureNotificationGroupAndChannelExists()
                notificationsDelegate.notificationManagerCompat.cancel(webNotification.tag, notificationId)

                val notification = nativeNotificationBridge.convertToAndroidNotification(
                    webNotification,
                    context,
                    NOTIFICATION_CHANNEL_ID,
                    activityClass,
                    SharedIdsHelper.getNextIdForTag(context, PENDING_INTENT_TAG),
                )
                if (webNotification.privateBrowsing) {
                    activePrivateTags.add(webNotification.tag)
                }
                dispatchedToDelegate = true
                withContext(Dispatchers.Main) {
                    notificationsDelegate.notify(
                        webNotification.tag,
                        notificationId,
                        notification,
                        onPermissionGranted = {
                            deferred.complete(true)
                        },
                        onPermissionRejected = {
                            if (webNotification.privateBrowsing) {
                                activePrivateTags.remove(webNotification.tag)
                            }
                            deferred.complete(false)
                        },
                    )
                }
            } catch (e: Exception) {
                logger.error("failed to show web notification", e)
            } finally {
                if (!dispatchedToDelegate || (deferred.isCompleted.not() && !notificationsDelegate.isRequestingPermission)) {
                    deferred.complete(false)
                }
            }
        }
        return deferred
    }

    override fun onCloseNotification(webNotification: WebNotification) {
        val notificationId = if (webNotification.privateBrowsing) {
            activePrivateTags.remove(webNotification.tag)
            PRIVATE_NOTIFICATION_ID
        } else {
            NOTIFICATION_ID
        }
        notificationsDelegate.notificationManagerCompat.cancel(webNotification.tag, notificationId)
    }

    fun cancelPrivateNotifications() {
        val tagsToCancel = synchronized(activePrivateTags) {
            activePrivateTags.toList().also { activePrivateTags.clear() }
        }
        tagsToCancel.forEach { tag ->
            notificationsDelegate.notificationManagerCompat.cancel(tag, PRIVATE_NOTIFICATION_ID)
        }
    }

    private fun ensureNotificationGroupAndChannelExists() {
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            context.getString(R.string.mozac_feature_notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        channel.setShowBadge(true)
        channel.lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE

        notificationsDelegate.notificationManagerCompat.createNotificationChannel(channel)
    }
}
