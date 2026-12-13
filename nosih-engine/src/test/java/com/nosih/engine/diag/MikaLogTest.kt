package com.nosih.engine.diag

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MikaLogTest {
    private val files = Files.createTempDirectory("files").toFile()
    private val forwarded = mutableListOf<String>()

    @Before fun setUp() {
        NosihLog.clearForTest()
        NosihLog.logcat = { level, tag, msg, _ -> forwarded += "$level/$tag: $msg" }
    }

    @After fun tearDown() = NosihLog.clearForTest()

    /** 照常转给 logcat,同时留在环里;满了丢最旧的。 */
    @Test fun keepsTheNewestEntriesAndStillForwards() {
        repeat(NosihLog.CAPACITY + 10) { NosihLog.w("T", "#$it") }
        NosihLog.e("T", "bad", IllegalStateException("boom"))
        val recent = NosihLog.recent()
        assertEquals(NosihLog.CAPACITY, recent.size)
        assertTrue(recent.first(), recent.first().endsWith("W/T: #11"))
        assertTrue(recent.last(), recent.last().contains("E/T: bad | java.lang.IllegalStateException: boom"))
        assertEquals("E/T: bad", forwarded.last())
    }

    /** 落到 files/logs/recent.log;下个进程起来时上次的那份改名成 previous.log。 */
    @Test fun flushWritesRecentAndInitKeepsThePreviousRun() {
        NosihLog.init(files)
        NosihLog.w("T", "before crash")
        NosihLog.flush()
        val logs = File(files, NosihLog.DIR)
        assertTrue(File(logs, NosihLog.RECENT).readText().contains("before crash"))
        NosihLog.init(files)
        assertTrue(File(logs, NosihLog.PREVIOUS).readText().contains("before crash"))
        assertTrue(NosihLog.files().any { it.name == NosihLog.PREVIOUS })
    }
}
