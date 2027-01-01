/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.lib.crash

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import mozilla.components.concept.base.crash.Breadcrumb
import mozilla.components.lib.crash.db.CrashDatabase
import mozilla.components.lib.crash.db.CrashReporterUnableToRestoreException
import mozilla.components.lib.crash.db.toCrash
import mozilla.components.lib.crash.db.toEntity
import mozilla.components.support.test.expectException
import mozilla.components.support.test.robolectric.testContext
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.mock
import java.lang.Thread.sleep
import java.lang.reflect.Modifier
import kotlin.test.assertIs
import kotlin.test.assertNotNull

@RunWith(AndroidJUnit4::class)
class CrashReporterTest {

    private lateinit var db: CrashDatabase

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(testContext, CrashDatabase::class.java).build()
        CrashReporter.reset()
    }

    @After
    fun tearDown() = runTest {
        db.close()
    }

    @Test
    fun `Calling install() will setup uncaught exception handler`() = runTest {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()

        CrashReporter(context = testContext).install(testContext)

        val newHandler = Thread.getDefaultUncaughtExceptionHandler()
        assertNotNull(newHandler)

        assertNotEquals(defaultHandler, newHandler)
    }

    @Test
    fun `CrashReporter is enabled by default`() = runTest {
        val reporter = CrashReporter(context = testContext).install(testContext)
        assertTrue(reporter.enabled)
    }

    @Test
    fun `CrashReporter stores crash locally when enabled`() = runTest {
        val reporter = CrashReporter(
            databaseProvider = { db },
        ).install(testContext)

        val crash = createUncaughtExceptionCrash()
        reporter.onCrash(crash)

        val stored = db.crashDao().getCrashesWithReports()
        assertNotNull(stored)
    }

    @Test
    fun `CrashReporter does not access database if disabled`() = runTest {
        val mockDb: CrashDatabase = mock()
        val reporter = CrashReporter(
            enabled = false,
            databaseProvider = { mockDb },
        ).install(testContext)

        reporter.onCrash(createUncaughtExceptionCrash())

        verifyNoInteractions(mockDb)
    }

    @Test
    fun `CrashReporter invokes handleCaughtExceptionSideEffects when uncaught exception occurs`() = runTest {
        val sideEffect: () -> Unit = mock()
        CrashReporter(
            context = testContext,
        ).install(testContext, sideEffect)

        val handler = Thread.getDefaultUncaughtExceptionHandler()
        assertNotNull(handler)
        assertNotNull(CrashReporter.requireInstance)
    }

    @Test
    fun `Internal reference is set after calling install`() = runTest {
        expectException<IllegalStateException> {
            CrashReporter.requireInstance
        }

        val reporter = CrashReporter(context = testContext)

        expectException<IllegalStateException> {
            CrashReporter.requireInstance
        }

        reporter.install(testContext)

        assertNotNull(CrashReporter.requireInstance)
    }

    @Test
    fun `requireInstance can trigger lazy initializer`() = runTest {
        expectException<IllegalStateException> {
            CrashReporter.requireInstance
        }

        var initializerCalled: CrashReporter? = null
        CrashReporter.registerDeferredInitializer {
            CrashReporter(context = testContext).install(testContext).also {
                initializerCalled = it
            }
        }

        assertEquals("Initializer should not be called until requireInstance is accessed", null, initializerCalled)

        val reified = CrashReporter.requireInstance
        assertEquals("requireInstance should return our instance", initializerCalled, reified)
    }

    @Test
    fun `CrashReporter instance writes are visible across threads`() = runTest {
        val instanceField = CrashReporter::class.java.getDeclaredField("instance")
        assertTrue(Modifier.isVolatile(instanceField.modifiers))
    }

    @Test
    fun `Breadcrumbs stores only max number of breadcrumbs`() = runTest {
        val testMessage = "test_Message"
        val testData = hashMapOf("1" to "one", "2" to "two")
        val testCategory = "testing_category"
        val testLevel = Breadcrumb.Level.CRITICAL
        val testType = Breadcrumb.Type.USER

        var crashReporter = CrashReporter(
            context = testContext,
            maxBreadCrumbs = 5,
        )

        repeat(10) {
            crashReporter.recordCrashBreadcrumb(Breadcrumb(testMessage, testData, testCategory, testLevel, testType))
        }
        assertEquals(crashReporter.crashBreadcrumbsCopy().size, 5)

        crashReporter = CrashReporter(
            context = testContext,
            maxBreadCrumbs = 5,
        )
        repeat(15) {
            crashReporter.recordCrashBreadcrumb(Breadcrumb(testMessage, testData, testCategory, testLevel, testType))
        }
        assertEquals(crashReporter.crashBreadcrumbsCopy().size, 5)
    }

    @Test
    fun `Breadcrumb priority queue stores the latest breadcrumbs`() = runTest {
        val testMessage = "test_Message"
        val testData = hashMapOf("1" to "one", "2" to "two")
        val testCategory = "testing_category"
        val testType = Breadcrumb.Type.USER
        val maxNum = 10

        val crashReporter = CrashReporter(
            context = testContext,
            maxBreadCrumbs = maxNum,
        )

        repeat(maxNum) {
            crashReporter.recordCrashBreadcrumb(
                Breadcrumb(testMessage, testData, testCategory, Breadcrumb.Level.CRITICAL, testType),
            )
            sleep(10)
        }

        crashReporter.crashBreadcrumbsCopy().let {
            for (i in 0 until maxNum) {
                assertEquals(it.elementAt(i).level, Breadcrumb.Level.CRITICAL)
            }

            var time = it[0].date
            for (i in 1 until it.size) {
                assertTrue(time.before(it[i].date))
                time = it[i].date
            }
        }

        repeat(maxNum) {
            crashReporter.recordCrashBreadcrumb(
                Breadcrumb(testMessage, testData, testCategory, Breadcrumb.Level.DEBUG, testType),
            )
            sleep(10)
        }

        crashReporter.crashBreadcrumbsCopy().let {
            for (i in 0 until maxNum) {
                assertEquals(it.elementAt(i).level, Breadcrumb.Level.DEBUG)
            }

            var time = it[0].date
            for (i in 1 until it.size) {
                assertTrue(time.before(it[i].date))
                time = it[i].date
            }
        }
    }

    @Test
    fun `Breadcrumb priority queue output list result is sorted by time`() = runTest {
        val testMessage = "test_Message"
        val testData = hashMapOf("1" to "one", "2" to "two")
        val testCategory = "testing_category"
        val testType = Breadcrumb.Type.USER
        val maxNum = 10

        val crashReporter = CrashReporter(
            context = testContext,
            maxBreadCrumbs = 5,
        )

        repeat(maxNum) {
            crashReporter.recordCrashBreadcrumb(
                Breadcrumb(testMessage, testData, testCategory, Breadcrumb.Level.DEBUG, testType),
            )
            sleep(10)
        }

        crashReporter.crashBreadcrumbsCopy().let {
            var time = it[0].date
            for (i in 1 until it.size) {
                assertTrue(time.before(it[i].date))
                time = it[i].date
            }
        }

        repeat(maxNum / 2) {
            crashReporter.recordCrashBreadcrumb(
                Breadcrumb(testMessage, testData, testCategory, Breadcrumb.Level.INFO, testType),
            )
            sleep(10)
        }

        crashReporter.crashBreadcrumbsCopy().let {
            var time = it[0].date
            for (i in 1 until it.size) {
                assertTrue(time.before(it[i].date))
                time = it[i].date
            }
        }
    }

    @Test
    fun `Round-trip through CrashEntity preserves (serializable) Throwable info`() = runTest {
        val crash = createUncaughtExceptionCrash()

        val entity = crash.toEntity()
        val otherCrash = entity.toCrash() as Crash.UncaughtExceptionCrash

        assertEquals(crash.throwable.javaClass, otherCrash.throwable.javaClass)
        assertEquals(crash.throwable.message, otherCrash.throwable.message)
        assertArrayEquals(crash.throwable.stackTrace, otherCrash.throwable.stackTrace)
    }

    @Test
    fun `Round-trip through CrashEntity for unserializable Throwable preserves stack`() = runTest {
        val crash = createUnserializableUncaughtExceptionCrash()
        val expectedMessage = "${crash.throwable.javaClass.name}: This exception has a bad field!"

        val entity = crash.toEntity()
        val otherCrash = entity.toCrash() as Crash.UncaughtExceptionCrash

        assertIs<CrashReporterUnableToRestoreException>(otherCrash.throwable)
        assertEquals(expectedMessage, otherCrash.throwable.message)
        assertArrayEquals(crash.throwable.stackTrace, otherCrash.throwable.stackTrace)
    }
}

private fun createUncaughtExceptionCrash(): Crash.UncaughtExceptionCrash {
    return Crash.UncaughtExceptionCrash(
        0,
        RuntimeException(),
        ArrayList(),
    )
}

private class UnserializableException(
    @Suppress("unused")
    val badField: Thread = Thread.currentThread(),
) : Exception("This exception has a bad field!")

private fun createUnserializableUncaughtExceptionCrash(): Crash.UncaughtExceptionCrash {
    val throwable = UnserializableException()
    return Crash.UncaughtExceptionCrash(
        0,
        throwable,
        ArrayList(),
    )
}
