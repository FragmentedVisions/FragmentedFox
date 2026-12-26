/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.webnotifications

import android.app.Activity
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import mozilla.components.browser.icons.BrowserIcons
import mozilla.components.browser.icons.Icon.Source
import mozilla.components.browser.icons.IconRequest
import mozilla.components.browser.icons.IconRequest.Size
import mozilla.components.concept.engine.webnotifications.WebNotification
import mozilla.components.support.ktx.kotlin.tryGetHostFromUrl
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

internal class NativeNotificationBridge(
    private val icons: BrowserIcons,
    @param:DrawableRes private val smallIcon: Int,
) {
    companion object {
        const val EXTRA_ON_CLICK = "mozac.feature.webnotifications.generic.onclick"
        const val EXTRA_ACTION = "mozac.feature.webnotifications.generic.action"
        const val EXTRA_TOKEN = "mozac.feature.webnotifications.generic.token"
        const val EXTRA_PRIVATE_BROWSING = "mozac.feature.webnotifications.generic.private"
        internal const val ACTION_NOTIFICATION_CLICK = "mozac.feature.webnotifications.generic.CLICK"
        val processToken: String = UUID.randomUUID().toString()
        private val pendingIntentRequestCode = AtomicInteger(0)
    }

    /**
     * Create a system [Notification] from this [WebNotification].
     */
    suspend fun convertToAndroidNotification(
        notification: WebNotification,
        context: Context,
        channelId: String,
        activityClass: Class<out Activity>?,
        requestId: Int,
    ): Notification {
        val builder = NotificationCompat.Builder(context, channelId)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        with(notification) {
            activityClass?.let { targetClass ->
                val intent = Intent(context, targetClass).apply {
                    action = ACTION_NOTIFICATION_CLICK
                    putExtra(EXTRA_ON_CLICK, notification.engineNotification)
                    putExtra(EXTRA_TOKEN, processToken)
                    putExtra(EXTRA_PRIVATE_BROWSING, notification.privateBrowsing)
                }

                PendingIntent.getActivity(
                    context,
                    pendingIntentRequestCode.incrementAndGet() xor requestId,
                    intent,
                    flags,
                ).apply {
                    builder.setContentIntent(this)
                }
            }

            builder.setSmallIcon(smallIcon)
                .setContentTitle(title)
                .setShowWhen(true)
                .setWhen(timestamp)
                .setAutoCancel(true)
                .setSilent(notification.silent)

            if (notification.privateBrowsing) {
                builder.setVisibility(NotificationCompat.VISIBILITY_SECRET)
            }

            activityClass?.let { targetClass ->
                for (browserAction in actions) {
                    val intent = Intent(context, targetClass).apply {
                        action = ACTION_NOTIFICATION_CLICK
                        putExtra(EXTRA_ON_CLICK, notification.engineNotification)
                        putExtra(EXTRA_ACTION, browserAction.name)
                        putExtra(EXTRA_TOKEN, processToken)
                        putExtra(EXTRA_PRIVATE_BROWSING, notification.privateBrowsing)
                    }
                    val pendingIntent = PendingIntent.getActivity(
                        context,
                        pendingIntentRequestCode.incrementAndGet() xor requestId,
                        intent,
                        flags,
                    )
                    val actionBuilder = NotificationCompat.Action.Builder(0, browserAction.title, pendingIntent)
                    builder.addAction(actionBuilder.build())
                }
            }

            if (!notification.privateBrowsing) {
                sourceUrl?.let {
                    builder.setSubText(it.tryGetHostFromUrl())
                }
            }

            body?.let {
                builder.setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            }

            if (!notification.privateBrowsing) {
                loadIcon(sourceUrl, iconUrl, Size.DEFAULT, true)?.let { iconBitmap ->
                    builder.setLargeIcon(iconBitmap)
                }
            }
        }

        return builder.build()
    }

    /**
     * Load an icon for a notification.
     */
    private suspend fun loadIcon(url: String?, iconUrl: String?, size: Size, isPrivate: Boolean): Bitmap? {
        url ?: return null
        iconUrl ?: return null
        val icon = icons.loadIcon(
            IconRequest(
                url = url,
                size = size,
                resources = listOf(
                    IconRequest.Resource(
                        url = iconUrl,
                        type = IconRequest.Resource.Type.MANIFEST_ICON,
                    ),
                ),
                isPrivate = isPrivate,
            ),
        ).await()

        return if (icon.source == Source.GENERATOR) null else icon.bitmap
    }
}
