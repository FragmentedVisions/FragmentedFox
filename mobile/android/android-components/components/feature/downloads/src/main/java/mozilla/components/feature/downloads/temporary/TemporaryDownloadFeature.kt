/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.downloads.temporary

import android.content.Context
import android.webkit.MimeTypeMap
import androidx.annotation.VisibleForTesting
import androidx.annotation.VisibleForTesting.Companion.PROTECTED
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.components.browser.state.state.content.ShareResourceState
import mozilla.components.concept.fetch.Client
import mozilla.components.concept.fetch.Headers
import mozilla.components.concept.fetch.Headers.Names.CONTENT_TYPE
import mozilla.components.concept.fetch.Request
import mozilla.components.concept.fetch.Response
import mozilla.components.support.base.feature.LifecycleAwareFeature
import mozilla.components.support.base.log.logger.Logger
import mozilla.components.support.ktx.kotlin.ifNullOrEmpty
import mozilla.components.support.ktx.kotlin.sanitizeURL
import mozilla.components.support.utils.DownloadUtils
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URLConnection
import kotlin.random.Random

/**
 * Default mime type for base64 images data URLs not containing the media type.
 */
@VisibleForTesting
internal const val DEFAULT_IMAGE_EXTENSION = "jpg"

/**
 * Subdirectory of Context.getCacheDir() where the resources to be shared are stored.
 *
 * Location must be kept in sync with the paths our FileProvider can share from.
 */
@VisibleForTesting
internal var cacheDirName = "mozac_share_cache"

private const val PRIVATE_CACHE_SUBDIR = "private"
private const val CACHE_CLEANUP_MAX_AGE_MS = 60_000L
private const val COPY_BUFFER_SIZE = 8192

/**
 * Base class for downloading resources from the internet and storing them in a temporary cache.
 *
 *  @property context Android context used for various platform interactions.
 *  @property httpClient Client used for downloading internet resources.
 *  @property ioDispatcher Coroutine dispatcher used for IO operations like the download operation
 *  and cleanup of old cached files. Defaults to IO.
 */
abstract class TemporaryDownloadFeature(
    private val context: Context,
    private val httpClient: Client,
    private val ioDispatcher: CoroutineDispatcher = IO,
) : LifecycleAwareFeature {

    val logger = Logger("TemporaryDownloadFeature")

    /**
     * At most time to allow for the file to be downloaded and action to be performed.
     *
     * This is used in the subclasses when implementing timeout
     */
    protected val operationTimeoutMs: Long = 20 * 1000L

    @VisibleForTesting(otherwise = VisibleForTesting.PROTECTED)
    var scope: CoroutineScope? = null

    override fun stop() {
        scope?.cancel()
        scope = null
    }

    init {
        CoroutineScope(ioDispatcher).launch {
            cleanupCache()
        }
    }

    @VisibleForTesting(otherwise = PROTECTED)
    internal suspend fun download(internetResource: ShareResourceState.InternetResource): File {
        return withContext(ioDispatcher) {
            val request = Request(
                internetResource.url.sanitizeURL(),
                private = internetResource.private,
                referrerUrl = internetResource.referrerUrl,
            )
            val response = if (internetResource.response == null) {
                httpClient.fetch(request)
            } else {
                requireNotNull(internetResource.response)
            }

            if (response.status != Response.SUCCESS) {
                response.close()
                // We experienced a problem trying to fetch the file, nothing more we can do.
                throw (RuntimeException("Resource is not available to download"))
            }

            var tempFile: File? = null
            try {
                response.body.useStream { input ->
                    val fileExtension = '.' + getFileExtension(response.headers, input)
                    tempFile = getTempFile(fileExtension, isPrivate = internetResource.private)
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(COPY_BUFFER_SIZE)
                        var bytesRead = input.read(buffer)
                        while (bytesRead >= 0) {
                            currentCoroutineContext().ensureActive()
                            output.write(buffer, 0, bytesRead)
                            bytesRead = input.read(buffer)
                        }
                    }
                }
            } catch (e: CancellationException) {
                tempFile?.delete()
                throw e
            } catch (e: Throwable) {
                tempFile?.delete()
                throw e
            }

            tempFile!!
        }
    }

    @VisibleForTesting
    internal fun getFilename(fileExtension: String) =
        Random.nextInt(0, Int.MAX_VALUE).toString() + fileExtension

    @VisibleForTesting
    internal fun getTempFile(fileExtension: String, isPrivate: Boolean = false) =
        File(getMediaShareCacheDirectory(isPrivate), getFilename(fileExtension))

    @VisibleForTesting
    internal fun getCacheDirectory() = File(context.cacheDir, cacheDirName)

    @VisibleForTesting
    internal fun getFileExtension(responseHeaders: Headers, responseStream: InputStream): String {
        val rawMimeType = URLConnection.guessContentTypeFromStream(responseStream) ?: responseHeaders[CONTENT_TYPE]
        val mimeType = DownloadUtils.sanitizeMimeType(rawMimeType)

        return MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType).ifNullOrEmpty { DEFAULT_IMAGE_EXTENSION }
    }

    @VisibleForTesting
    internal fun getMediaShareCacheDirectory(isPrivate: Boolean = false): File {
        val baseDir = getCacheDirectory()
        val targetDir = if (isPrivate) File(baseDir, PRIVATE_CACHE_SUBDIR) else baseDir
        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }
        return targetDir
    }

    @VisibleForTesting
    internal fun cleanupCache() {
        logger.debug("Deleting previous cache of shared files")
        val cutoff = System.currentTimeMillis() - CACHE_CLEANUP_MAX_AGE_MS
        val success = getCacheDirectory().listFiles()?.all { file ->
            if (file.lastModified() < cutoff) {
                file.deleteRecursively()
            } else {
                true
            }
        } ?: true
        if (!success) {
            logger.debug("Cleanup incomplete: some files were locked or could not be removed.")
        }
    }

    protected fun coroutineExceptionHandler(action: String) =
        CoroutineExceptionHandler { _, throwable ->
            when (throwable) {
                is CancellationException -> {
                    logger.debug("The $action operation timed out or was cancelled.")
                }
                else -> {
                    logger.error("Failed to $action resource", throwable)
                }
            }
        }
}
