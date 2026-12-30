/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.browser.thumbnails.storage

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.annotation.WorkerThread
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import mozilla.components.browser.thumbnails.R
import mozilla.components.browser.thumbnails.utils.ThumbnailDiskCache
import mozilla.components.concept.base.images.ImageLoadRequest
import mozilla.components.concept.base.images.ImageSaveRequest
import mozilla.components.support.base.log.logger.Logger
import mozilla.components.support.base.utils.NamedThreadFactory
import mozilla.components.support.images.DesiredSize
import mozilla.components.support.images.decoder.AndroidImageDecoder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors

private const val MAXIMUM_SCALE_FACTOR = 2.0f

// Number of worker threads we are using internally.
private const val THREADS = 3
private const val PRIVATE_MEMORY_CACHE_MAX_BYTES = 8 * 1024 * 1024
private const val PRIVATE_ENCODING_QUALITY = 90
private const val THUMBNAILS_DIR_NAME = "mozac_browser_thumbnails"
private const val PRIVATE_THUMBNAILS_DIR_NAME = "private_thumbnails"

internal val sharedDiskCache = ThumbnailDiskCache()
internal val privateMemoryCache = object : LruCache<String, ByteArray>(PRIVATE_MEMORY_CACHE_MAX_BYTES) {
    override fun sizeOf(key: String, value: ByteArray): Int = value.size
}
private val cacheMutex = Mutex()

/**
 * Thumbnail storage layer which handles saving and loading normal thumbnails from disk cache
 * and private thumbnails from a bounded in-memory cache.
 */
class ThumbnailStorage(
    private val context: Context,
    jobDispatcher: CoroutineDispatcher = Executors.newFixedThreadPool(
        THREADS,
        NamedThreadFactory("ThumbnailStorage"),
    ).asCoroutineDispatcher(),
) {
    private val decoders = AndroidImageDecoder()
    private val logger = Logger("ThumbnailStorage")
    private val maximumSize =
        context.resources.getDimensionPixelSize(R.dimen.mozac_browser_thumbnails_maximum_size)
    private val scope = CoroutineScope(SupervisorJob() + jobDispatcher)

    init {
        scope.launch {
            cacheMutex.withLock {
                privateMemoryCache.evictAll()
                deleteLeftoverPrivateDiskCache()
            }
        }
    }

    private fun deleteLeftoverPrivateDiskCache() {
        File(File(context.noBackupFilesDir, THUMBNAILS_DIR_NAME), PRIVATE_THUMBNAILS_DIR_NAME).deleteRecursively()
        File(File(context.cacheDir, THUMBNAILS_DIR_NAME), PRIVATE_THUMBNAILS_DIR_NAME).deleteRecursively()
    }

    /**
     * Clears all the stored thumbnails in the disk and private memory caches.
     */
    fun clearThumbnails(): Job =
        scope.launch {
            cacheMutex.withLock {
                logger.debug("Cleared all thumbnails from cache")
                sharedDiskCache.clear(context)
                privateMemoryCache.evictAll()
            }
        }

    /**
     * Deletes the given thumbnail [Bitmap] from the cache with the provided session ID or url
     * as its key.
     */
    fun deleteThumbnail(sessionIdOrUrl: String, isPrivate: Boolean): Job =
        scope.launch {
            cacheMutex.withLock {
                logger.debug("Removed thumbnail from cache (sessionIdOrUrl = $sessionIdOrUrl)")
                if (isPrivate) {
                    privateMemoryCache.remove(sessionIdOrUrl)
                } else {
                    sharedDiskCache.removeThumbnailData(context, sessionIdOrUrl)
                }
            }
        }

    /**
     * Asynchronously loads a thumbnail [Bitmap] for the given [ImageLoadRequest].
     */
    fun loadThumbnail(request: ImageLoadRequest): Deferred<Bitmap?> = scope.async {
        loadThumbnailInternal(request).also { loadedThumbnail ->
            if (loadedThumbnail != null) {
                logger.debug(
                    "Loaded thumbnail (id = ${request.id}, " +
                        "generationId = ${loadedThumbnail.generationId})",
                )
            } else {
                logger.debug("No thumbnail loaded (id = ${request.id})")
            }
        }
    }

    @WorkerThread
    private fun loadThumbnailInternal(request: ImageLoadRequest): Bitmap? {
        val desiredSize = DesiredSize(
            targetSize = request.size,
            minSize = request.size,
            maxSize = maximumSize,
            maxScaleFactor = MAXIMUM_SCALE_FACTOR,
        )

        val data = if (request.isPrivate) {
            privateMemoryCache.get(request.id)
        } else {
            sharedDiskCache.getThumbnailData(context, request)
        }

        if (data != null) {
            return decoders.decode(data, desiredSize)
        }

        return null
    }

    /**
     * Stores the given thumbnail [Bitmap] into the cache with the provided [ImageSaveRequest]
     * as its key.
     */
    fun saveThumbnail(request: ImageSaveRequest, bitmap: Bitmap): Job =
        scope.launch {
            if (bitmap.isRecycled) return@launch
            cacheMutex.withLock {
                if (bitmap.isRecycled) return@withLock
                logger.debug(
                    "Saved thumbnail (id = $request, " +
                        "generationId = ${bitmap.generationId})",
                )
                if (request.isPrivate) {
                    val output = ByteArrayOutputStream()
                    if (bitmap.compress(Bitmap.CompressFormat.JPEG, PRIVATE_ENCODING_QUALITY, output)) {
                        val bytes = output.toByteArray()
                        if (bytes.isNotEmpty() && bytes.size <= PRIVATE_MEMORY_CACHE_MAX_BYTES) {
                            privateMemoryCache.put(request.id, bytes)
                        }
                    }
                } else {
                    sharedDiskCache.putThumbnailBitmap(context, request, bitmap)
                }
            }
        }
}
