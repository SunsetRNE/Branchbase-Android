package com.branchbase.terminal

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * 能力桥的退出码（客户端脚本原样 `exit`）。
 *
 * 0 成功；1 远端 / 引擎 / 未知失败；2 用法错；3 找不到；4 要登录或令牌失效；5 本机动作当前做不了；6 桥本身不可用。
 *
 * public：壳里的接线类要按这些码抛 [TerminalBridgeException]。
 */
object TerminalBridgeExit {
    const val OK = 0
    const val FAILED = 1
    const val USAGE = 2
    const val NOT_FOUND = 3
    const val AUTH = 4
    const val UNAVAILABLE = 5
    const val BRIDGE = 6
}

/**
 * 错误体 `{"error":{"code":…,"message":…}}` 里的稳定码（脚本按码分支，不要按文案）。
 *
 * public：壳里的接线类要按这些码抛 [TerminalBridgeException]。
 */
object TerminalBridgeErrorCode {
    const val USAGE = "USAGE"
    const val NOT_FOUND = "NOT_FOUND"
    const val UNAUTHORIZED = "UNAUTHORIZED"
    const val FORBIDDEN = "FORBIDDEN"
    const val RATE_LIMITED = "RATE_LIMITED"
    const val NETWORK = "NETWORK"
    const val ENGINE = "ENGINE"
    const val NOT_SIGNED_IN = "NOT_SIGNED_IN"
    const val NOT_FOREGROUND = "NOT_FOREGROUND"
    const val CLIPBOARD_EMPTY = "CLIPBOARD_EMPTY"
    const val NOTIFICATION_DENIED = "NOTIFICATION_DENIED"
    const val UNSAFE_URL = "UNSAFE_URL"
    const val BAD_REQUEST = "BAD_REQUEST"
    const val UNAUTHORIZED_PEER = "UNAUTHORIZED_PEER"
    const val UNAVAILABLE = "BRIDGE_UNAVAILABLE"
    const val BUSY = "BUSY"
    const val INTERNAL = "INTERNAL"
}

/**
 * 能力实现（壳）抛出的失败：带稳定码与退出码，由命令层原样变成错误体。
 *
 * `message` 是给人看的英文一句（命令行的文案不本地化，见 `terminal-design.md` §5.8）。
 */
class TerminalBridgeException(
    val code: String,
    message: String,
    val exitCode: Int = TerminalBridgeExit.FAILED,
) : Exception(message)

/** 错误体（成功时标准输出是数据，失败时标准错误是这个对象）。 */
internal fun terminalBridgeErrorBody(code: String, message: String): String =
    BridgeJson.encode(mapOf("error" to mapOf("code" to code, "message" to message)))

/** 一条请求：命令名 + 参数（参数里不含 NUL —— argv 本来就带不了 NUL）。 */
data class TerminalBridgeRequest(val command: String, val args: List<String>)

/** 请求头：命令名 + 参数个数。 */
data class TerminalBridgeHeader(val command: String, val argc: Int)

/** 请求不合法（头格式不对、截断、超长）。连接照常回一条错误体再关。 */
class TerminalBridgeProtocolException(message: String) : IOException(message)

/**
 * 能力桥的线上协议（纯 Kotlin，JVM 可单测）。
 *
 * ## 为什么是「一行头 + NUL 结尾的参数」而不是 HTTP / JSON
 *
 * 客户端是终端里的 shell 脚本，传输用系统的 `nc -U`（toybox）：它只会把标准输入原样倒进 socket。
 * JSON 请求体要在 shell 里转义任意参数（引号、换行、控制字符）很容易错；NUL 结尾的参数不用转义，
 * mksh 的 `printf '%s\0' "$@"` 直接就能发。参数个数写在头里，服务端不用等 EOF 就知道收完了
 * （`nc` 读完标准输入后未必半关连接）。
 *
 * ## 请求
 *
 * ```
 * BB1 <command> <argc>\n
 * <arg1>\0<arg2>\0…<argN>\0
 * ```
 *
 * `BB1` 是协议版本；`<command>` 是 `[a-z][a-z0-9_-]{0,31}`；`<argc>` 是十进制 0..64。
 *
 * ## 响应
 *
 * ```
 * <exitCode>\n
 * <body>
 * ```
 *
 * `exitCode` 是十进制退出码（0 = 成功）；`body` 是 UTF-8 文本 —— 成功时是给标准输出的数据，
 * 失败时是给标准错误的错误体。服务端写完就关连接，客户端的 `nc` 随之结束。
 */
object TerminalBridgeProtocol {

    const val MAGIC = "BB1"
    const val MAX_HEADER_BYTES = 256
    const val MAX_ARGS = 64
    const val MAX_ARG_BYTES = 2 shl 20

    private val COMMAND = Regex("[a-z][a-z0-9_-]{0,31}")

    /** 请求头：`BB1 <command> <argc>`；不合法返回 `null`。 */
    fun parseHeader(line: String): TerminalBridgeHeader? {
        val parts = line.split(' ')
        if (parts.size != 3 || parts[0] != MAGIC) return null
        val command = parts[1]
        if (!COMMAND.matches(command)) return null
        // 只认纯十进制数字（`toIntOrNull` 连 `+1`、`-0` 都收，头里不该有这些）
        val count = parts[2]
        if (count.isEmpty() || count.length > 2 || !count.all { it in '0'..'9' }) return null
        val argc = count.toIntOrNull() ?: return null
        if (argc > MAX_ARGS) return null
        return TerminalBridgeHeader(command, argc)
    }

    /**
     * 从 [input] 读一条完整请求。
     *
     * @throws TerminalBridgeProtocolException 头不合法 / 截断 / 超长（调用方回 `BAD_REQUEST`）。
     */
    fun read(input: InputStream): TerminalBridgeRequest {
        val header = parseHeader(readLine(input)) ?: throw TerminalBridgeProtocolException("malformed request header")
        val args = ArrayList<String>(header.argc)
        repeat(header.argc) { args += readArg(input) }
        return TerminalBridgeRequest(header.command, args)
    }

    /** 写一条响应并刷出去。 */
    fun write(output: OutputStream, exitCode: Int, body: String) {
        output.write("$exitCode\n".toByteArray(Charsets.US_ASCII))
        output.write(body.toByteArray(Charsets.UTF_8))
        output.flush()
    }

    private fun readLine(input: InputStream): String {
        val out = ByteArrayOutputStream(64)
        while (true) {
            val byte = input.read()
            if (byte < 0) throw TerminalBridgeProtocolException("truncated request header")
            if (byte == '\n'.code) break
            if (out.size() >= MAX_HEADER_BYTES) throw TerminalBridgeProtocolException("request header too long")
            out.write(byte)
        }
        return out.toByteArray().toString(Charsets.US_ASCII)
    }

    private fun readArg(input: InputStream): String {
        val out = ByteArrayOutputStream(64)
        while (true) {
            val byte = input.read()
            if (byte < 0) throw TerminalBridgeProtocolException("truncated request")
            if (byte == 0) break
            if (out.size() >= MAX_ARG_BYTES) throw TerminalBridgeProtocolException("argument too long")
            out.write(byte)
        }
        return out.toByteArray().toString(Charsets.UTF_8)
    }
}
