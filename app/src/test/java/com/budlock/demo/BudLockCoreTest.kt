package com.budlock.demo

import org.junit.Assert.assertEquals
import org.junit.Test

class BudLockCoreTest {
    private var heard = ""
    private fun core() = BudLockCore({ 123456L }, { code -> heard = code; true }, { true })

    @Test
    fun insecureLinkIsRejected() {
        assertEquals(BlResult.INSECURE, core().request("A", false, 0))
    }

    @Test
    fun happyPathAndNoReplay() {
        val c = core()
        assertEquals(BlResult.OK, c.request("A", true, 0))
        assertEquals(BlResult.BUSY, c.request("B", true, 1))
        assertEquals(BlResult.NO_REQUEST, c.submit("B", heard, true, 1))
        assertEquals(BlResult.OK, c.submit("A", heard, true, 2))
        assertEquals(BlResult.NO_REQUEST, c.submit("A", "123456", true, 3))
    }

    @Test
    fun codeExpires() {
        val c = core()
        c.request("A", true, 0)
        assertEquals(BlResult.EXPIRED, c.submit("A", "123456", true, BudLockCore.TTL_MS))
    }

    @Test
    fun threeWrongTriesBlock() {
        val c = core()
        c.request("A", true, 0)
        assertEquals(BlResult.WRONG, c.submit("A", "000000", true, 1))
        assertEquals(BlResult.WRONG, c.submit("A", "1", true, 1))
        assertEquals(BlResult.BLOCKED, c.submit("A", "000000", true, 1))
        assertEquals(BlResult.BLOCKED, c.request("A", true, 2))
    }

    @Test
    fun phoneWithoutRequestChangesNothing() {
        val c = core()
        c.request("A", true, 0)
        for (i in 0 until 10) assertEquals(BlResult.NO_REQUEST, c.submit("B", "000000", true, 1))
        assertEquals(BlResult.OK, c.submit("A", "123456", true, 2))
    }
}
