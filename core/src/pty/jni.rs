//! PTY 的 JNI 导出 —— 对应 Kotlin 侧 `com.branchbase.terminal.PtyNative` 的 `external fun`。
//!
//! 命名遵循 JNI 规范：`Java_<包名>_<类名>_<方法名>`。出错一律抛 `RuntimeException` 或返回负数
//! （读 / 写返回 `-errno`），不 panic、不 abort —— 终端页的会话线程直接跑在这些函数上。

use std::ffi::CString;
use std::os::unix::io::RawFd;

use jni::objects::{JByteArray, JClass, JIntArray, JObjectArray, JString};
use jni::sys::{jbyte, jint};
use jni::JNIEnv;

use super::{
    create_subprocess, create_wake_pipe, kill_group, poll_readable, read, set_window_size, wait_for,
    write, WindowSize,
};

fn cstring(env: &mut JNIEnv, s: &JString) -> Result<CString, String> {
    let text = env
        .get_string(s)
        .map_err(|e| e.to_string())?
        .to_string_lossy()
        .into_owned();
    CString::new(text).map_err(|_| "字符串里有 NUL".to_string())
}

fn cstring_array(env: &mut JNIEnv, arr: &JObjectArray) -> Result<Vec<CString>, String> {
    let n = env.get_array_length(arr).map_err(|e| e.to_string())?;
    let mut out = Vec::with_capacity(n as usize);
    for i in 0..n {
        let obj = env
            .get_object_array_element(arr, i)
            .map_err(|e| e.to_string())?;
        out.push(cstring(env, &JString::from(obj))?);
    }
    Ok(out)
}

fn throw(env: &mut JNIEnv, msg: String) -> jint {
    let _ = env.throw_new("java/lang/RuntimeException", msg);
    -1
}

fn dim(v: jint, min: jint) -> u16 {
    v.clamp(min, i16::MAX as jint) as u16
}

fn window_size(rows: jint, cols: jint, cell_width: jint, cell_height: jint) -> WindowSize {
    WindowSize {
        rows: dim(rows, 1),
        cols: dim(cols, 1),
        cell_width: dim(cell_width, 0),
        cell_height: dim(cell_height, 0),
    }
}

/// 启动子进程并返回 PTY 主端 fd；pid 写进 `pid_out[0]`。失败抛 `RuntimeException` 并返回 -1。
#[no_mangle]
pub extern "system" fn Java_com_branchbase_terminal_PtyNative_nativeCreateSubprocess<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    cmd: JString<'local>,
    cwd: JString<'local>,
    args: JObjectArray<'local>,
    env_vars: JObjectArray<'local>,
    pid_out: JIntArray<'local>,
    rows: jint,
    cols: jint,
    cell_width: jint,
    cell_height: jint,
) -> jint {
    let built = (|| -> Result<RawFd, String> {
        let cmd = cstring(&mut env, &cmd)?;
        let cwd = cstring(&mut env, &cwd)?;
        let argv = cstring_array(&mut env, &args)?;
        let envp = cstring_array(&mut env, &env_vars)?;
        let child = create_subprocess(
            &cmd,
            &cwd,
            &argv,
            &envp,
            window_size(rows, cols, cell_width, cell_height),
        )
        .map_err(|e| format!("create_subprocess 失败：errno={e}"))?;
        env.set_int_array_region(&pid_out, 0, &[child.pid])
            .map_err(|e| e.to_string())?;
        Ok(child.master_fd)
    })();
    match built {
        Ok(fd) => fd as jint,
        Err(msg) => throw(&mut env, msg),
    }
}

/// 通知 PTY 新的窗口尺寸（行 / 列 / 单元格像素）。
#[no_mangle]
pub extern "system" fn Java_com_branchbase_terminal_PtyNative_nativeSetWindowSize(
    _env: JNIEnv,
    _class: JClass,
    fd: jint,
    rows: jint,
    cols: jint,
    cell_width: jint,
    cell_height: jint,
) {
    set_window_size(
        fd as RawFd,
        window_size(rows, cols, cell_width, cell_height),
    );
}

/// 阻塞读 `length` 字节进 `buf[offset..]`：返回字节数，0 = EOF，负数 = `-errno`。
#[no_mangle]
pub extern "system" fn Java_com_branchbase_terminal_PtyNative_nativeRead<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    fd: jint,
    buf: JByteArray<'local>,
    offset: jint,
    length: jint,
) -> jint {
    if length <= 0 {
        return 0;
    }
    let mut tmp = vec![0 as jbyte; length as usize];
    // SAFETY: `tmp` 恰好 `length` 字节，可变借用与长度一致。
    let bytes = unsafe { std::slice::from_raw_parts_mut(tmp.as_mut_ptr() as *mut u8, tmp.len()) };
    let n = read(fd as RawFd, bytes);
    if n > 0 {
        if let Err(e) = env.set_byte_array_region(&buf, offset, &tmp[..n as usize]) {
            return throw(&mut env, e.to_string());
        }
    }
    n
}

/// 建一根唤醒管道（两端 `O_CLOEXEC`）：`out[0]` = 读端 fd，`out[1]` = 写端 fd。失败抛 `RuntimeException`。
#[no_mangle]
pub extern "system" fn Java_com_branchbase_terminal_PtyNative_nativeCreateWakePipe<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    out: JIntArray<'local>,
) {
    match create_wake_pipe() {
        Ok(fds) => {
            if let Err(e) = env.set_int_array_region(&out, 0, &fds) {
                // 写不回去就把两个 fd 关掉，别漏在进程里。
                unsafe {
                    libc::close(fds[0]);
                    libc::close(fds[1]);
                }
                let _ = env.throw_new("java/lang/RuntimeException", e.to_string());
            }
        }
        Err(e) => {
            let _ = env.throw_new("java/lang/RuntimeException", format!("pipe2 失败：errno={e}"));
        }
    }
}

/// 等 PTY 主端可读或唤醒管道可读（`timeout_ms` < 0 = 一直等）：
/// 1 = 可读（含对端挂断），2 = 被唤醒，0 = 超时，负数 = `-errno`。
#[no_mangle]
pub extern "system" fn Java_com_branchbase_terminal_PtyNative_nativePoll(
    _env: JNIEnv,
    _class: JClass,
    fd: jint,
    wake_fd: jint,
    timeout_ms: jint,
) -> jint {
    poll_readable(fd as RawFd, wake_fd as RawFd, timeout_ms)
}

/// 写 `buf[offset..offset+length]`：返回字节数，负数 = `-errno`。
#[no_mangle]
pub extern "system" fn Java_com_branchbase_terminal_PtyNative_nativeWrite<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    fd: jint,
    buf: JByteArray<'local>,
    offset: jint,
    length: jint,
) -> jint {
    if length <= 0 {
        return 0;
    }
    let mut tmp = vec![0 as jbyte; length as usize];
    if let Err(e) = env.get_byte_array_region(&buf, offset, &mut tmp) {
        return throw(&mut env, e.to_string());
    }
    // SAFETY: `tmp` 恰好 `length` 字节，只读借用与长度一致。
    let bytes = unsafe { std::slice::from_raw_parts(tmp.as_ptr() as *const u8, tmp.len()) };
    write(fd as RawFd, bytes)
}

/// 阻塞等子进程结束：正常退出返回退出码，被信号杀死返回 `-信号号`。
#[no_mangle]
pub extern "system" fn Java_com_branchbase_terminal_PtyNative_nativeWaitFor(
    _env: JNIEnv,
    _class: JClass,
    pid: jint,
) -> jint {
    wait_for(pid as libc::pid_t)
}

/// 关闭 PTY 主端 fd。
#[no_mangle]
pub extern "system" fn Java_com_branchbase_terminal_PtyNative_nativeClose(
    _env: JNIEnv,
    _class: JClass,
    fd: jint,
) {
    unsafe {
        libc::close(fd as RawFd);
    }
}

/// 给子进程所在的进程组发信号；返回 0 成功，否则 -1。
#[no_mangle]
pub extern "system" fn Java_com_branchbase_terminal_PtyNative_nativeKill(
    _env: JNIEnv,
    _class: JClass,
    pid: jint,
    sig: jint,
) -> jint {
    kill_group(pid as libc::pid_t, sig)
}
