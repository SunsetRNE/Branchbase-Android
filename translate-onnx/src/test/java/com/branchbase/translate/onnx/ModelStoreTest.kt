package com.branchbase.translate.onnx

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress

/**
 * 模型仓库的钉子：清单解析、断点续传、SHA-256 校验、`.ready` 指纹、删除。
 *
 * 用 JDK 自带的 `HttpServer` 起一个本地服务器（不碰外网）。
 */
class ModelStoreTest {

    private lateinit var server: HttpServer
    private lateinit var root: File
    private val ranges = mutableListOf<String?>()

    private val aBytes = ByteArray(300_000) { (it % 251).toByte() }
    private val bBytes = ByteArray(120_000) { (it % 97).toByte() }
    private val aSha = sha(aBytes)
    private val bSha = sha(bBytes)

    /** 为 true 时服务器不理 `Range`（返回 200 + 全文）。 */
    private var ignoreRange = false

    /** 大于 0 时服务器按这个字节数分块写、每块之间停 [chunkDelayMs] 毫秒（0 = 一次写完）。 */
    private var chunkSize = 0
    private var chunkDelayMs = 0L

    private fun sha(bytes: ByteArray): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun base(): String = "http://127.0.0.1:${server.address.port}"

    private val manifestJson: String
        get() = """
        {"models":[{"id":"m1","from":"en","to":"zh-CN","quant":"int8","files":[
          {"name":"a.bin","bytes":${aBytes.size},"sha256":"$aSha","urls":["${base()}/files/a.bin"]},
          {"name":"b.bin","bytes":${bBytes.size},"sha256":"$bSha","urls":["${base()}/files/b.bin"]}]}]}
        """.trimIndent()

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/models.json") { ex -> reply(ex, manifestJson.toByteArray(), "application/json") }
        server.createContext("/files/a.bin") { ex -> serveFile(ex, aBytes) }
        server.createContext("/files/b.bin") { ex -> serveFile(ex, bBytes) }
        server.createContext("/bad.bin") { ex -> reply(ex, ByteArray(100) { 1 }, "application/octet-stream") }
        server.start()
        root = File(System.getProperty("java.io.tmpdir"), "model-store-test-${System.nanoTime()}")
        root.mkdirs()
    }

    @After
    fun tearDown() {
        server.stop(0)
        root.deleteRecursively()
    }

    private fun reply(ex: HttpExchange, body: ByteArray, type: String) {
        ex.responseHeaders.add("Content-Type", type)
        ex.sendResponseHeaders(200, body.size.toLong())
        ex.responseBody.use { it.write(body) }
    }

    private fun serveFile(ex: HttpExchange, body: ByteArray) {
        val range = ex.requestHeaders.getFirst("Range")
        ranges += range
        val from = if (!ignoreRange && range != null) range.removePrefix("bytes=").substringBefore('-').toInt() else 0
        val slice = body.copyOfRange(from, body.size)
        if (from > 0) ex.responseHeaders.add("Content-Range", "bytes $from-${body.size - 1}/${body.size}")
        ex.sendResponseHeaders(if (from > 0) 206 else 200, slice.size.toLong())
        ex.responseBody.use { out ->
            try {
                if (chunkSize <= 0) {
                    out.write(slice)
                    return@use
                }
                var offset = 0
                while (offset < slice.size) {
                    val n = minOf(chunkSize, slice.size - offset)
                    out.write(slice, offset, n)
                    out.flush()
                    offset += n
                    if (chunkDelayMs > 0) Thread.sleep(chunkDelayMs)
                }
            } catch (_: Exception) {
                // 客户端取消后连接已断：服务器这边写失败是预期，不让栈刷满测试输出
            }
        }
    }

    private fun store(): ModelStore = ModelStore(root, "${base()}/models.json")

    @Test
    fun manifest_parses() {
        val m = ModelManifest.parse(manifestJson)
        assertEquals(1, m.models.size)
        val e = m.models.single()
        assertEquals("m1", e.id)
        assertEquals("int8", e.quant)
        assertEquals(listOf("a.bin", "b.bin"), e.files.map { it.name })
        assertEquals(aBytes.size.toLong(), e.files.first().bytes)
    }

    @Test
    fun download_verifies_and_marks_ready() = runBlocking {
        val s = store()
        assertTrue(s.refreshManifest().isSuccess)
        assertFalse(s.isReady("m1"))
        // 清单在但文件没下：指纹已可算（缓存变体随清单走），就绪态仍是 false
        assertEquals("m1|int8|${aSha.take(8)}", s.fingerprint("m1"))

        val progress = mutableListOf<Pair<Long, Long>>()
        val r = s.download("m1") { done, total -> progress += done to total }
        assertTrue(r.exceptionOrNull()?.toString() ?: "ok", r.isSuccess)

        assertTrue(s.isReady("m1"))
        assertTrue(File(s.directoryOf("m1"), "a.bin").readBytes().contentEquals(aBytes))
        assertEquals("m1|int8|${aSha.take(8)}", s.fingerprint("m1"))
        assertEquals((aBytes.size + bBytes.size).toLong(), progress.last().first)
        assertEquals(progress.last().first, progress.last().second)
        // 全量下载不带 Range
        assertTrue(ranges.all { it == null })
    }

    @Test
    fun resume_from_existing_part() = runBlocking {
        val s = store()
        s.refreshManifest()
        val dir = s.directoryOf("m1").apply { mkdirs() }
        File(dir, "a.bin.part").writeBytes(aBytes.copyOfRange(0, 100_000))

        val r = s.download("m1")
        assertTrue(r.exceptionOrNull()?.toString() ?: "ok", r.isSuccess)
        assertTrue(File(dir, "a.bin").readBytes().contentEquals(aBytes))
        assertEquals("bytes=100000-", ranges.first())
    }

    @Test
    fun server_ignoring_range_restarts() = runBlocking {
        ignoreRange = true
        val s = store()
        s.refreshManifest()
        val dir = s.directoryOf("m1").apply { mkdirs() }
        File(dir, "a.bin.part").writeBytes(aBytes.copyOfRange(0, 100_000))

        val r = s.download("m1")
        assertTrue(r.exceptionOrNull()?.toString() ?: "ok", r.isSuccess)
        assertTrue(File(dir, "a.bin").readBytes().contentEquals(aBytes))
        assertTrue(s.isReady("m1"))
    }

    @Test
    fun checksum_mismatch_drops_part() = runBlocking {
        val bad = """
        {"models":[{"id":"m1","from":"en","to":"zh-CN","quant":"int8","files":[
          {"name":"a.bin","bytes":100,"sha256":"${"0".repeat(64)}","urls":["${base()}/bad.bin"]}]}]}
        """.trimIndent()
        val s = ModelStore(root, "${base()}/models.json")
        server.removeContext("/models.json")
        server.createContext("/models.json") { ex -> reply(ex, bad.toByteArray(), "application/json") }
        s.refreshManifest()

        val r = s.download("m1")
        assertTrue(r.isFailure)
        assertTrue(r.exceptionOrNull()!!.message!!.contains("校验失败"))
        assertFalse(File(s.directoryOf("m1"), "a.bin.part").exists())
        assertFalse(s.isReady("m1"))
    }

    @Test
    fun unknown_model_cannot_download() = runBlocking {
        val s = store()
        s.refreshManifest()
        val r = s.download("天知道")
        assertTrue(r.isFailure)
        assertFalse(s.isReady("天知道"))
    }

    @Test
    fun delete_clears_ready_state() = runBlocking {
        val s = store()
        s.refreshManifest()
        val r = s.download("m1")
        assertTrue(r.exceptionOrNull()?.toString() ?: "ok", r.isSuccess)
        assertTrue(s.isReady("m1"))
        s.delete("m1")
        assertFalse(s.isReady("m1"))
        assertFalse(s.directoryOf("m1").exists())
    }

    @Test
    fun manifest_failure_is_returned_not_thrown() = runBlocking {
        val s = ModelStore(root, "${base()}/404.json")
        val r = s.refreshManifest()
        assertTrue(r.isFailure)
        assertEquals(null, s.manifest())
    }

    @Test
    fun progress_is_reported_per_chunk() = runBlocking {
        chunkSize = 8_000
        val s = store()
        s.refreshManifest()
        val progress = mutableListOf<Pair<Long, Long>>()
        val r = s.download("m1") { done, total -> progress += done to total }
        assertTrue(r.exceptionOrNull()?.toString() ?: "ok", r.isSuccess)
        // 按**块**回调：远多于「每个文件一次」（两个文件）
        assertTrue("进度应按块而不是按文件回调：${progress.size}", progress.size > 4)
        assertTrue("进度必须单调不减", progress.zipWithNext().all { (a, b) -> b.first >= a.first })
        assertTrue("进度不能超过总量", progress.all { it.first <= it.second })
        assertEquals((aBytes.size + bBytes.size).toLong(), progress.last().first)
        assertEquals(progress.last().first, progress.last().second)
    }

    @Test
    fun cancel_stops_within_one_chunk_and_keeps_part() = runBlocking {
        chunkSize = 4_000
        chunkDelayMs = 20
        val s = store()
        s.refreshManifest()
        val firstChunk = CompletableDeferred<Unit>()
        val job = launch(Dispatchers.IO) {
            s.download("m1") { done, _ -> if (done > 0) firstChunk.complete(Unit) }
        }
        withTimeout(15_000) { firstChunk.await() }
        job.cancelAndJoin()
        assertTrue("取消后协程应处于已取消状态", job.isCancelled)

        val part = File(s.directoryOf("m1"), "a.bin.part")
        assertTrue("已下的部分要留在 .part 里等续传", part.isFile && part.length() > 0)
        assertTrue("取消后不该把剩下的写完", part.length() < aBytes.size)
        assertFalse("取消后不该写 .ready", s.isReady("m1"))
        assertFalse("取消后不该接着下第二个文件", File(s.directoryOf("m1"), "b.bin").exists())

        // 取消留下的 .part 下次接着下（Range 从已下的长度起）
        val kept = part.length()
        chunkDelayMs = 0
        val resumed = s.download("m1")
        assertTrue(resumed.exceptionOrNull()?.toString() ?: "ok", resumed.isSuccess)
        assertTrue(s.isReady("m1"))
        assertEquals("bytes=$kept-", ranges.filterNotNull().first())
    }
}
