package com.branchbase.terminal

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 能力桥的线上协议：请求头、参数 framing、响应 framing。
 *
 * 客户端是 shell 脚本（`printf` + `nc`），服务端这一头必须和它逐字节对得上：
 * 「一行头 + 每个参数一个 NUL」，参数个数写在头里（不靠 EOF）。
 */
class TerminalBridgeProtocolTest {

    private fun requestBytes(header: String, vararg args: String): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(header.toByteArray(Charsets.US_ASCII))
        args.forEach { arg ->
            out.write(arg.toByteArray(Charsets.UTF_8))
            out.write(0)
        }
        return out.toByteArray()
    }

    private fun read(bytes: ByteArray): TerminalBridgeRequest =
        TerminalBridgeProtocol.read(ByteArrayInputStream(bytes))

    // ── 请求头 ──

    @Test
    fun headerParsesCommandAndArgumentCount() {
        val header = TerminalBridgeProtocol.parseHeader("BB1 repo 2")
        assertEquals("repo", header?.command)
        assertEquals(2, header?.argc)
        assertEquals(0, TerminalBridgeProtocol.parseHeader("BB1 help 0")?.argc)
        assertEquals(64, TerminalBridgeProtocol.parseHeader("BB1 pr 64")?.argc)
    }

    @Test
    fun malformedHeadersAreRejected() {
        listOf(
            "",
            "BB1",
            "BB1 repo",
            "BB2 repo 1",
            "BB1 Repo 1",
            "BB1 repo  1",
            "BB1 repo 1 ",
            "BB1 repo -1",
            "BB1 repo +1",
            "BB1 repo 1.0",
            "BB1 repo 65",
            "BB1 repo 999",
            "BB1 repo x",
            "BB1  repo 1",
            "BB1 repo 1 extra",
            "BB1 re po 1",
            "BB1 repo\r 1",
        ).forEach { line ->
            assertNull("不该通过：[$line]", TerminalBridgeProtocol.parseHeader(line))
        }
    }

    // ── 读请求 ──

    @Test
    fun readsHeaderAndNulTerminatedArguments() {
        val request = read(requestBytes("BB1 issue 4\n", "view", "owner/name", "12", "--json"))
        assertEquals("issue", request.command)
        assertEquals(listOf("view", "owner/name", "12", "--json"), request.args)
    }

    @Test
    fun argumentsSurviveEverythingTheShellCanSend() {
        // 空参数、换行、引号、反斜杠、控制字符、UTF-8 —— 都不用转义
        val args = arrayOf("", "a b", "line1\nline2", "\"quoted\"", "back\\slash", "tab\there", "\u0001\u001B", "中文 ✓", "--")
        val request = read(requestBytes("BB1 clip ${args.size}\n", *args))
        assertEquals(args.toList(), request.args)
    }

    @Test
    fun readsARequestWithoutArguments() {
        val request = read(requestBytes("BB1 help 0\n"))
        assertEquals("help", request.command)
        assertEquals(emptyList<String>(), request.args)
    }

    @Test
    fun ignoresBytesAfterTheLastArgument() {
        // 客户端多倒进来的字节（下一个请求的头）不该被当成参数
        val bytes = requestBytes("BB1 task 1\n", "list") + "BB1 repo 0\n".toByteArray()
        assertEquals(listOf("list"), read(bytes).args)
    }

    @Test
    fun truncatedRequestsAreProtocolErrors() {
        val noHeader = "BB1 repo".toByteArray()
        val empty = ByteArray(0)
        val headerOnly = "BB1 repo 2\n".toByteArray()
        val missingNul = "BB1 repo 1\nlist".toByteArray()
        listOf(noHeader, empty, headerOnly, missingNul).forEach { bytes ->
            val failure = runCatching { read(bytes) }.exceptionOrNull()
            assertTrue("截断的请求要报协议错：${bytes.size} 字节", failure is TerminalBridgeProtocolException)
        }
    }

    @Test
    fun oversizedHeaderIsRejected() {
        val long = "BB1 " + "a".repeat(TerminalBridgeProtocol.MAX_HEADER_BYTES) + " 0\n"
        val failure = runCatching { read(long.toByteArray()) }.exceptionOrNull()
        assertTrue(failure is TerminalBridgeProtocolException)
    }

    @Test
    fun oversizedArgumentIsRejected() {
        val huge = "x".repeat(TerminalBridgeProtocol.MAX_ARG_BYTES + 1)
        val failure = runCatching { read(requestBytes("BB1 clip 1\n", huge)) }.exceptionOrNull()
        assertTrue(failure is TerminalBridgeProtocolException)
    }

    @Test
    fun malformedHeaderIsAProtocolError() {
        val failure = runCatching { read(requestBytes("BB1 repo two\n", "list")) }.exceptionOrNull()
        assertTrue(failure is TerminalBridgeProtocolException)
    }

    // ── 写响应 ──

    @Test
    fun responseIsExitCodeLineThenBody() {
        val out = ByteArrayOutputStream()
        TerminalBridgeProtocol.write(out, 3, "{\"error\":{}}")
        assertEquals("3\n{\"error\":{}}", out.toByteArray().toString(Charsets.UTF_8))
    }

    @Test
    fun responseKeepsBodyBytesExact() {
        val out = ByteArrayOutputStream()
        TerminalBridgeProtocol.write(out, 0, "中文\n\"x\"")
        val bytes = out.toByteArray()
        assertEquals("0\n", bytes.copyOfRange(0, 2).toString(Charsets.US_ASCII))
        assertEquals("中文\n\"x\"", bytes.copyOfRange(2, bytes.size).toString(Charsets.UTF_8))
    }
}
