/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.lib.crash

import android.content.Context
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import mozilla.components.concept.base.crash.Breadcrumb
import mozilla.components.concept.base.crash.CrashReporting
import mozilla.components.lib.crash.CrashReporter.Companion.requireInstance
import mozilla.components.lib.crash.db.CrashDatabase
import mozilla.components.lib.crash.db.insertCrashSafely
import mozilla.components.lib.crash.db.toEntity
import mozilla.components.lib.crash.handler.ExceptionHandler
import mozilla.components.support.base.log.logger.Logger

/**
 * Stores a list of `Breadcrumb` objects for the crash reporter.
 *
 * This is shared between multiple threads and needs to be thread-safe.
 */
private class BreadcrumbList(val maxBreadCrumbs: Int) {
    private val breadcrumbs = ArrayDeque<Breadcrumb>()

    @Synchronized
    internal fun copy(): ArrayList<Breadcrumb> {
        return ArrayList<Breadcrumb>(breadcrumbs)
    }

    @Synchronized
    internal fun add(breadcrumb: Breadcrumb) {
        if (breadcrumbs.size >= maxBreadCrumbs) {
            breadcrumbs.removeFirst()
        }
        breadcrumbs.add(breadcrumb)
    }
}

/**
 * Local-only crash recorder implementing [CrashReporting] without uploading crash reports or telemetry.
 *
 * @property enabled Enable/Disable local crash recording.
 *
 * @param enabled Enable/Disable local crash recording.
 * @param maxBreadCrumbs Maximum number of crash breadcrumbs to keep in memory.
 * @param runtimeTagProviders Providers of runtime metadata attached to locally stored crashes.
 */
class CrashReporter internal constructor(
    enabled: Boolean = true,
    private val maxBreadCrumbs: Int = 30,
    private val runtimeTagProviders: List<RuntimeTagProvider> = emptyList(),
    databaseProvider: () -> CrashDatabase,
) : CrashReporting {

    /**
     * Create a local-only [CrashReporter] using the default on-device [CrashDatabase].
     */
    constructor(
        context: Context,
        enabled: Boolean = true,
        maxBreadCrumbs: Int = 30,
        runtimeTagProviders: List<RuntimeTagProvider> = emptyList(),
    ) : this(
        enabled = enabled,
        maxBreadCrumbs = maxBreadCrumbs,
        runtimeTagProviders = runtimeTagProviders,
        databaseProvider = { CrashDatabase.get(context) },
    )

    var enabled: Boolean = enabled

    private val database: CrashDatabase by lazy { databaseProvider() }

    internal val logger = Logger("mozac/CrashReporter")

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    private val crashBreadcrumbs = BreadcrumbList(maxBreadCrumbs)

    private val runtimeTags: Map<String, String>
        get() = runtimeTagProviders.fold(emptyMap()) { acc, provider -> acc + provider() }

    /**
     * Install this [CrashReporter] instance to capture uncaught exceptions locally.
     */
    fun install(
        @Suppress("UNUSED_PARAMETER", "UnusedParameter") applicationContext: Context,
        handleCaughtExceptionSideEffects: (() -> Unit)? = null,
    ): CrashReporter {
        instance = this

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        val handler = ExceptionHandler(
            crashReporter = this,
            defaultExceptionHandler = defaultHandler,
            handleCaughtException = handleCaughtExceptionSideEffects,
        )
        Thread.setDefaultUncaughtExceptionHandler(handler)

        return this
    }

    /**
     * Get a copy of the crashBreadcrumbs.
     */
    fun crashBreadcrumbsCopy(): ArrayList<Breadcrumb> {
        return crashBreadcrumbs.copy()
    }

    /**
     * Record a caught exception in the local log without uploading.
     */
    override fun submitCaughtException(throwable: Throwable): Job {
        logger.warn("Caught exception recorded locally", throwable)
        return CompletableDeferred(Unit)
    }

    /**
     * Add a crash breadcrumb.
     */
    override fun recordCrashBreadcrumb(breadcrumb: Breadcrumb) {
        crashBreadcrumbs.add(breadcrumb)
    }

    /**
     * Called when an uncaught exception occurs to persist crash information locally.
     */
    internal fun onCrash(crash: Crash) {
        if (!enabled) {
            return
        }

        val crashWithTags = crash.withTags(runtimeTags)

        logger.info("Received crash: $crashWithTags")

        database.crashDao().insertCrashSafely(crashWithTags.toEntity())
    }

    companion object {
        @Volatile
        private var instance: CrashReporter? = null

        private var deferredInitializer: (() -> CrashReporter)? = null

        @VisibleForTesting
        internal fun reset() {
            instance = null
            deferredInitializer = null
        }

        /**
         * Register a deferred initializer that will be called lazily when [requireInstance] is accessed.
         *
         * @param initializer A function that returns a configured and installed CrashReporter instance.
         */
        fun registerDeferredInitializer(initializer: () -> CrashReporter) = synchronized(this) {
            deferredInitializer = initializer
        }

        internal val requireInstance: CrashReporter
            get() = synchronized(this) {
                instance?.let { return it }

                deferredInitializer?.let { initializer ->
                    return initializer().also {
                        it.logger.info("Ran deferred CrashReporter initializer")
                        instance = it
                        deferredInitializer = null
                    }
                }

                throw IllegalStateException(
                    "You need to call install() or registerDeferredInitializer() on your" +
                        " CrashReporter from Application.onCreate().",
                )
            }
    }
}
