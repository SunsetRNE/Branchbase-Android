package com.branchbase.terminal

/**
 * 伪终端与子进程的原生底座：Rust 内核的 `core/src/pty/`，编进主应用已有的 `libbranchbase_core.so`。
 *
 * 约定：
 * - 读 / 写 / 等待类函数**阻塞**，只能在会话线程上调用；出错返回负数（`-errno`）或抛
 *   `RuntimeException`，不崩进程；
 * - 参数表与 `core/src/pty/jni.rs` 逐位对齐，由 `:app` 的 `PtyNativeSignatureTest` 钉住 ——
 *   参数表对不上编译期查不出来，真机调用时才炸 `UnsatisfiedLinkError`。
 */
object PtyNative {

    init {
        System.loadLibrary("branchbase_core")
    }

    /** 启动子进程（`fork` + `setsid` + `execve`），返回 PTY 主端 fd；子进程 pid 写进 [pidOut] 的第 0 位。 */
    external fun nativeCreateSubprocess(
        cmd: String,
        cwd: String,
        args: Array<String>,
        envVars: Array<String>,
        pidOut: IntArray,
        rows: Int,
        cols: Int,
        cellWidth: Int,
        cellHeight: Int,
    ): Int

    /** 通知 PTY 新的窗口尺寸（行 / 列 / 单元格像素）。 */
    external fun nativeSetWindowSize(fd: Int, rows: Int, cols: Int, cellWidth: Int, cellHeight: Int)

    /** 建一根唤醒管道（两端 `O_CLOEXEC`）：`out[0]` = 读端 fd，`out[1]` = 写端 fd。失败抛 `RuntimeException`。 */
    external fun nativeCreateWakePipe(out: IntArray)

    /**
     * 等 PTY 主端可读或唤醒管道可读（[timeoutMs] < 0 = 一直等）：
     * 1 = 可读（含对端挂断），2 = 被唤醒，0 = 超时，负数 = `-errno`。
     */
    external fun nativePoll(fd: Int, wakeFd: Int, timeoutMs: Int): Int

    /** 阻塞读 [length] 字节进 `buf[offset..]`：返回字节数，0 = EOF，负数 = `-errno`。 */
    external fun nativeRead(fd: Int, buf: ByteArray, offset: Int, length: Int): Int

    /** 写 `buf[offset..offset+length]`：返回字节数，负数 = `-errno`。 */
    external fun nativeWrite(fd: Int, buf: ByteArray, offset: Int, length: Int): Int

    /** 阻塞等子进程结束：正常退出返回退出码，被信号杀死返回 `-信号号`。 */
    external fun nativeWaitFor(pid: Int): Int

    /** 关闭 PTY 主端 fd。 */
    external fun nativeClose(fd: Int)

    /** 给子进程所在的进程组发信号；返回 0 成功，否则 -1。 */
    external fun nativeKill(pid: Int, sig: Int): Int
}
