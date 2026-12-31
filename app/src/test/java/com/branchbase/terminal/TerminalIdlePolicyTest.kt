package com.branchbase.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TerminalIdlePolicy] 的钉子：`/proc/<pid>/stat` 的前台进程组解析（进程名带空格与括号也要认得），
 * 以及「空闲够久 **且** 前面没有命令在跑」才结束 —— 有命令在跑或读不到时一律不结束。
 *
 * 放在 `:app` 的单测里是因为 CI 的 android job 只跑 `:app` 的单测（与 [OutputGateTest] 同款理由）。
 */
class TerminalIdlePolicyTest {

    /** 括号后依次是 state ppid pgrp session tty_nr tpgid。 */
    private fun stat(comm: String, pgrp: Int, tpgid: Int, pid: Int = 1234): String =
        "$pid ($comm) S 1 $pgrp $pid 34816 $tpgid 4194304 123 0 0 0"

    @Test
    fun shellAtPromptHasNoForegroundJob() {
        assertEquals(false, TerminalIdlePolicy.foregroundJob(stat("sh", pgrp = 1234, tpgid = 1234)))
    }

    @Test
    fun otherForegroundGroupMeansJobRunning() {
        assertEquals(true, TerminalIdlePolicy.foregroundJob(stat("sh", pgrp = 1234, tpgid = 1300)))
    }

    @Test
    fun commWithSpacesAndParenthesesStillParses() {
        assertEquals(true, TerminalIdlePolicy.foregroundJob(stat("a (b) c", pgrp = 42, tpgid = 77, pid = 42)))
        assertEquals(false, TerminalIdlePolicy.foregroundJob(stat("a (b) c", pgrp = 42, tpgid = 42, pid = 42)))
    }

    @Test
    fun noForegroundGroupMeansNoJob() {
        assertEquals(false, TerminalIdlePolicy.foregroundJob(stat("sh", pgrp = 1234, tpgid = 0)))
    }

    @Test
    fun unreadableContentReturnsNull() {
        assertNull(TerminalIdlePolicy.foregroundJob(""))
        assertNull(TerminalIdlePolicy.foregroundJob("1234 sh S 1 1234 1234 34816 1234"))
        assertNull(TerminalIdlePolicy.foregroundJob("1234 (sh) S 1 1234"))
        assertNull(TerminalIdlePolicy.foregroundJob("1234 (sh) S 1 x 1234 34816 1234"))
    }

    @Test
    fun endsOnlyWhenIdleLongEnoughAndNoForegroundJob() {
        val now = 100_000_000L
        val timeout = TerminalIdlePolicy.IDLE_TIMEOUT_MS
        assertTrue(TerminalIdlePolicy.shouldEnd(now - timeout, now, foregroundJob = false))
        assertTrue(TerminalIdlePolicy.shouldEnd(now - timeout - 1, now, foregroundJob = false))
        assertFalse(TerminalIdlePolicy.shouldEnd(now - timeout + 1, now, foregroundJob = false))
    }

    @Test
    fun neverEndsWhileAJobRunsOrStatIsUnreadable() {
        val now = 100_000_000L
        val longAgo = now - TerminalIdlePolicy.IDLE_TIMEOUT_MS * 10
        assertFalse(TerminalIdlePolicy.shouldEnd(longAgo, now, foregroundJob = true))
        assertFalse(TerminalIdlePolicy.shouldEnd(longAgo, now, foregroundJob = null))
    }

    @Test
    fun customTimeoutApplies() {
        val now = 100_000_000L
        assertTrue(TerminalIdlePolicy.shouldEnd(now - 60_000L, now, foregroundJob = false, timeoutMs = 60_000L))
        assertFalse(TerminalIdlePolicy.shouldEnd(now - 59_000L, now, foregroundJob = false, timeoutMs = 60_000L))
    }
}
