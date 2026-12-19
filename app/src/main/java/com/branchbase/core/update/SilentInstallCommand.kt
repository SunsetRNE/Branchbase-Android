package com.branchbase.core.update

import com.branchbase.core.root.shellQuote

/**
 * 静默安装命令的**唯一拼法**（root 与 Shizuku / adb 两档共用；纯函数，能单测）。
 *
 * 固定 `--user 0`：只装到 0 号用户，不装到 999 / 998 / 997 等分身用户目录（用户裁决 2026-12-17）。
 *
 * **包经管道交给 `pm`**（`cat '<包>' | pm install -r --user 0 -S <字节数>`）：`cmd` 的标准输入是管道，
 * 不是安装包本身。2026-12-19 真机日志（versionCode 699）：标准输入直接重定向到安装包（`< '<包>'`）时，
 * 两档都报 `cmd: Failure calling service package: Failed transaction (2147483646)`。那句是原生 `cmd` 打的
 * —— 发给 system_server 的 binder 事务被内核拒了，Java 侧没跑到。内核 `binder_translate_fd()` 在 fd 交接前
 * 调 `security_binder_transfer_file()`，SELinux 要 system_server 对这个标签的文件有 `fd use` + `file read`；
 * 下载落在 `getExternalFilesDir`（FUSE，`u:object_r:fuse:s0`）答不上来 —— 2026-12-18 日志里同一条检查
 * 已在用户态被拒过一次（`System server has no access to read file context u:object_r:fuse:s0`）。
 * 管道没有文件标签，`adb install` 走的就是这条。
 *
 * 路径只由这条命令自己（root / shell 身份）打开。`cat` 与 `pm` 写绝对路径，不依赖调用方的 `PATH`
 * （用户服务那个进程的 `PATH` 不归我们管）。
 */
internal fun silentInstallCommand(apkPath: String, sizeBytes: Long): String =
    "/system/bin/cat ${shellQuote(apkPath)} | /system/bin/pm install -r --user 0 -S $sizeBytes"
