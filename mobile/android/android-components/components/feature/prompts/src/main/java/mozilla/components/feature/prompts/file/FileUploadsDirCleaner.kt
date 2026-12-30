/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.prompts.file

import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.components.concept.engine.prompt.PromptRequest.File.Companion.DEFAULT_UPLOADS_DIR_NAME
import mozilla.components.support.base.log.logger.Logger
import java.io.File
import java.io.IOException

/**
 * A storage implementation for organizing temporal uploads metadata to be clean up.
 */
@OptIn(DelicateCoroutinesApi::class)
class FileUploadsDirCleaner(
    private val scope: CoroutineScope = GlobalScope,
    private val ioDispatcher: CoroutineDispatcher = IO,
    private val cacheDirectory: () -> File,
) {
    private val logger = Logger("FileUploadsDirCleaner")

    private val cacheDir by lazy { cacheDirectory() }

    private val queueLock = Any()

    @VisibleForTesting
    internal var fileNamesToBeDeleted: List<String> = emptyList()

    /**
     * Enqueue the [fileName] for future clean up.
     */
    internal fun enqueueForCleanup(fileName: String) {
        synchronized(queueLock) {
            fileNamesToBeDeleted = fileNamesToBeDeleted + fileName
        }
        logger.info("File $fileName added to the upload cleaning queue.")
    }

    /**
     * Remove all the temporary file uploads.
     */
    internal fun cleanRecentUploads() {
        val isEmpty = synchronized(queueLock) { fileNamesToBeDeleted.isEmpty() }
        // Don't do anything if we don't have any files to delete.
        if (isEmpty) {
            return
        }
        performCleanRecentUploads()
    }

    @VisibleForTesting
    internal fun performCleanRecentUploads() {
        scope.launch(ioDispatcher) {
            val cacheUploadDirectory = File(getCacheDir(), DEFAULT_UPLOADS_DIR_NAME)
            val snapshot = synchronized(queueLock) {
                fileNamesToBeDeleted.also { fileNamesToBeDeleted = emptyList() }
            }
            val failed = snapshot.filter { fileName ->
                if (fileName.isBlank()) {
                    return@filter false
                }
                try {
                    val file = File(cacheUploadDirectory, fileName)
                    if (file.exists() && !file.delete()) {
                        logger.error("Unable to delete the temporal file $fileName")
                        true
                    } else {
                        logger.info("Temporal file $fileName deleted")
                        false
                    }
                } catch (e: IOException) {
                    logger.error("Unable to delete the temporal file $fileName", e)
                    true
                }
            }
            if (failed.isNotEmpty()) {
                synchronized(queueLock) {
                    fileNamesToBeDeleted = failed + fileNamesToBeDeleted
                }
            }
        }
    }

    /**
     * Remove the file uploads directory if exists.
     */
    suspend fun cleanUploadsDirectory() {
        withContext(ioDispatcher) {
            val cacheUploadDirectory = File(getCacheDir(), DEFAULT_UPLOADS_DIR_NAME)
            if (cacheUploadDirectory.exists()) {
                // To not collide with users uploading while, we are cleaning
                // previous files, lets rename the directory.
                val cacheUploadDirectoryToDelete = File(getCacheDir(), "/uploads_to_be_deleted")
                if (cacheUploadDirectoryToDelete.exists()) {
                    cacheUploadDirectoryToDelete.deleteRecursively()
                }
                if (cacheUploadDirectory.renameTo(cacheUploadDirectoryToDelete)) {
                    cacheUploadDirectoryToDelete.deleteRecursively()
                } else {
                    cacheUploadDirectory.deleteRecursively()
                }
                logger.info("Removed the temporal files under /uploads")
            }
        }
    }

    private suspend fun getCacheDir(): File = withContext(ioDispatcher) {
        cacheDir
    }
}
