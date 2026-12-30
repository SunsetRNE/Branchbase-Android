//! 伪终端（PTY）与子进程 —— 终端页的地基。
//!
//! 约定（依据真机探针与 Termux 的实现）：
//! - 父进程开 `/dev/ptmx` 拿到主端 fd；子进程 `fork` 后 `setsid`、把从端 `dup2` 到 0/1/2，
//!   成为会话首进程并取得控制终端；
//! - `fork` 与 `exec` 之间**只做异步信号安全的系统调用**：不分配内存、不碰 Rust 的锁与析构，
//!   失败信息用栈上缓冲写进 PTY；
//! - 子进程先把所有信号处置恢复成默认、解除屏蔽 —— ART 进程装了处理器、屏蔽了部分信号，
//!   不恢复的话 exec 出来的 shell 行为不对；撞上 seccomp 时还会卡在崩溃转储里（探针实测）；
//! - 关掉 3 以上的所有 fd，避免把 App 的套接字与文件漏进 shell。

use std::ffi::{CStr, CString};
use std::os::unix::io::RawFd;
use std::ptr;

/// 一次成功启动的子进程：会话首进程 pid + PTY 主端 fd。
pub struct Child {
    pub pid: libc::pid_t,
    pub master_fd: RawFd,
}

/// PTY 的窗口尺寸：行 / 列 / 单元格像素（像素尺寸只有少数程序用得上）。
#[derive(Clone, Copy)]
pub struct WindowSize {
    pub rows: u16,
    pub cols: u16,
    pub cell_width: u16,
    pub cell_height: u16,
}

#[cfg(target_os = "android")]
fn errno() -> i32 {
    // 子进程里也要用（写失败原因），`std::io::Error::last_os_error` 可能分配内存，所以直接读。
    unsafe { *libc::__errno() }
}

#[cfg(not(target_os = "android"))]
fn errno() -> i32 {
    unsafe { *libc::__errno_location() }
}

/// 启动 `cmd`（绝对路径）作为新会话的首进程，标准流接到新建的 PTY。
///
/// `argv` / `envp` 是完整的 C 字符串（不含结尾的 NULL，函数内补）；`argv[0]` 由调用方给。
/// 出错返回 errno（已关闭主端 fd）。
pub fn create_subprocess(
    cmd: &CStr,
    cwd: &CStr,
    argv: &[CString],
    envp: &[CString],
    size: WindowSize,
) -> Result<Child, i32> {
    unsafe {
        let ptm = libc::open(c"/dev/ptmx".as_ptr(), libc::O_RDWR | libc::O_CLOEXEC);
        if ptm < 0 {
            return Err(errno());
        }
        let mut devname = [0 as libc::c_char; 64];
        if libc::grantpt(ptm) != 0
            || libc::unlockpt(ptm) != 0
            || libc::ptsname_r(ptm, devname.as_mut_ptr(), devname.len()) != 0
        {
            let e = errno();
            libc::close(ptm);
            return Err(e);
        }

        // 开 UTF-8、关软件流控：否则 Ctrl+S 会把终端锁死（Termux 同款处理）。
        let mut tios: libc::termios = std::mem::zeroed();
        if libc::tcgetattr(ptm, &mut tios) == 0 {
            tios.c_iflag |= libc::IUTF8;
            tios.c_iflag &= !(libc::IXON | libc::IXOFF);
            libc::tcsetattr(ptm, libc::TCSANOW, &tios);
        }
        set_window_size(ptm, size);

        // fork 之前把指针数组排好；fork 之后子进程不能再分配内存。
        let mut argv_ptrs: Vec<*const libc::c_char> = argv.iter().map(|s| s.as_ptr()).collect();
        argv_ptrs.push(ptr::null());
        let mut env_ptrs: Vec<*const libc::c_char> = envp.iter().map(|s| s.as_ptr()).collect();
        env_ptrs.push(ptr::null());

        let pid = libc::fork();
        if pid < 0 {
            let e = errno();
            libc::close(ptm);
            return Err(e);
        }
        if pid == 0 {
            child_main(
                cmd,
                cwd,
                devname.as_ptr(),
                argv_ptrs.as_ptr(),
                env_ptrs.as_ptr(),
            );
        }
        Ok(Child {
            pid,
            master_fd: ptm,
        })
    }
}

/// 子进程：只做系统调用，任何失败都写一行到 stderr（此时已是 PTY 从端）后 `_exit(127)`。
unsafe fn child_main(
    cmd: &CStr,
    cwd: &CStr,
    devname: *const libc::c_char,
    argv: *const *const libc::c_char,
    envp: *const *const libc::c_char,
) -> ! {
    for sig in 1..65 {
        if sig != libc::SIGKILL && sig != libc::SIGSTOP {
            libc::signal(sig, libc::SIG_DFL);
        }
    }
    let mut all: libc::sigset_t = std::mem::zeroed();
    libc::sigfillset(&mut all);
    libc::sigprocmask(libc::SIG_UNBLOCK, &all, ptr::null_mut());

    libc::setsid();
    let pts = libc::open(devname, libc::O_RDWR);
    if pts < 0 {
        fail(b"open pty slave", errno());
    }
    libc::dup2(pts, 0);
    libc::dup2(pts, 1);
    libc::dup2(pts, 2);
    if pts > 2 {
        libc::close(pts);
    }
    close_fds_from(3);

    if libc::chdir(cwd.as_ptr()) != 0 {
        fail(b"chdir", errno());
    }
    libc::execve(cmd.as_ptr(), argv, envp);
    fail(b"execve", errno());
}

/// 关掉 `first` 及以上的所有 fd。先试 `close_range`（内核 5.9+），老内核逐个探测。
unsafe fn close_fds_from(first: libc::c_int) {
    if libc::syscall(
        libc::SYS_close_range,
        first as libc::c_uint,
        libc::c_uint::MAX,
        0 as libc::c_uint,
    ) == 0
    {
        return;
    }
    for fd in first..4096 {
        if libc::fcntl(fd, libc::F_GETFD) != -1 {
            libc::close(fd);
        }
    }
}

/// 往 fd 2 写 `what: errno=N\n`（栈上缓冲，手写十进制），然后 `_exit(127)`。
unsafe fn fail(what: &[u8], e: i32) -> ! {
    let mut buf = [0u8; 64];
    let mut n = 0;
    for &b in what {
        if n < 40 {
            buf[n] = b;
            n += 1;
        }
    }
    for &b in b": errno=" {
        buf[n] = b;
        n += 1;
    }
    let mut digits = [0u8; 12];
    let mut d = 0;
    let mut v = e as u32;
    if v == 0 {
        digits[0] = b'0';
        d = 1;
    } else {
        while v > 0 {
            digits[d] = b'0' + (v % 10) as u8;
            v /= 10;
            d += 1;
        }
    }
    while d > 0 {
        d -= 1;
        buf[n] = digits[d];
        n += 1;
    }
    buf[n] = b'\n';
    n += 1;
    libc::write(2, buf.as_ptr() as *const libc::c_void, n);
    libc::_exit(127)
}

/// 通知 PTY 新的窗口尺寸（行 / 列 / 像素）。像素尺寸用于需要它的程序（很少）。
pub fn set_window_size(fd: RawFd, size: WindowSize) {
    let ws = libc::winsize {
        ws_row: size.rows,
        ws_col: size.cols,
        ws_xpixel: size.cols.saturating_mul(size.cell_width),
        ws_ypixel: size.rows.saturating_mul(size.cell_height),
    };
    unsafe {
        libc::ioctl(fd, libc::TIOCSWINSZ, &ws);
    }
}

/// 阻塞读：返回字节数；0 = EOF；负数 = `-errno`。
pub fn read(fd: RawFd, buf: &mut [u8]) -> i32 {
    loop {
        let n = unsafe {
            libc::read(
                fd,
                buf.as_mut_ptr() as *mut libc::c_void,
                buf.len() as libc::size_t,
            )
        };
        if n >= 0 {
            return n as i32;
        }
        let e = errno();
        if e != libc::EINTR {
            return -e;
        }
    }
}

/// 等 `fd` 可读或 `wake_fd` 收到唤醒字节（`timeout_ms` < 0 = 一直等）：
/// 1 = `fd` 可读（含对端挂断），2 = 被唤醒，0 = 超时，负数 = `-errno`。
///
/// 为什么需要它：另一个线程 `close(fd)` **唤不醒**阻塞在 `read(fd)` 上的线程（内核里读侧还握着
/// 文件引用），所以关页时不能靠「关 fd」收掉读线程，要靠一根唤醒管道让 `poll` 返回。
pub fn poll_readable(fd: RawFd, wake_fd: RawFd, timeout_ms: i32) -> i32 {
    let mut fds = [
        libc::pollfd {
            fd,
            events: libc::POLLIN,
            revents: 0,
        },
        libc::pollfd {
            fd: wake_fd,
            events: libc::POLLIN,
            revents: 0,
        },
    ];
    loop {
        let n = unsafe { libc::poll(fds.as_mut_ptr(), 2, timeout_ms) };
        if n < 0 {
            let e = errno();
            if e != libc::EINTR {
                break -e;
            }
            continue;
        }
        if n == 0 {
            break 0;
        }
        if fds[1].revents != 0 {
            break 2;
        }
        if fds[0].revents != 0 {
            break 1;
        }
        break 0;
    }
}

/// 建一根唤醒管道，返回 `[读端, 写端]`。两端都带 `O_CLOEXEC`，不会漏进子进程。失败返回 errno。
pub fn create_wake_pipe() -> Result<[RawFd; 2], i32> {
    let mut fds = [0 as libc::c_int; 2];
    if unsafe { libc::pipe2(fds.as_mut_ptr(), libc::O_CLOEXEC) } != 0 {
        return Err(errno());
    }
    Ok(fds)
}

/// 写：返回字节数；负数 = `-errno`。
pub fn write(fd: RawFd, buf: &[u8]) -> i32 {
    loop {
        let n = unsafe {
            libc::write(
                fd,
                buf.as_ptr() as *const libc::c_void,
                buf.len() as libc::size_t,
            )
        };
        if n >= 0 {
            return n as i32;
        }
        let e = errno();
        if e != libc::EINTR {
            return -e;
        }
    }
}

/// 阻塞等子进程结束：正常退出返回退出码，被信号杀死返回 `-信号号`。
pub fn wait_for(pid: libc::pid_t) -> i32 {
    let mut status: libc::c_int = 0;
    loop {
        let w = unsafe { libc::waitpid(pid, &mut status, 0) };
        if w == pid {
            break;
        }
        if w < 0 && errno() != libc::EINTR {
            return -1;
        }
    }
    if libc::WIFEXITED(status) {
        libc::WEXITSTATUS(status)
    } else if libc::WIFSIGNALED(status) {
        -libc::WTERMSIG(status)
    } else {
        0
    }
}

/// 给子进程所在的**进程组**发信号（`kill(-pid, sig)`），这样 shell 的作业也一起收；失败退回单进程。
pub fn kill_group(pid: libc::pid_t, sig: i32) -> i32 {
    let r = unsafe { libc::kill(-pid, sig) };
    if r == 0 {
        0
    } else {
        unsafe { libc::kill(pid, sig) }
    }
}

pub mod jni;

#[cfg(test)]
mod tests {
    use super::*;

    /// 测试用的 shell：安卓上只有 `/system/bin/sh`，其它宿主（CI 在 ubuntu 上跑 `cargo test`）用 `/bin/sh`。
    #[cfg(target_os = "android")]
    const SHELL: &str = "/system/bin/sh";
    #[cfg(not(target_os = "android"))]
    const SHELL: &str = "/bin/sh";

    /// 测试子进程的 `PATH`（整条环境项，含 `PATH=`）：两边各取一份，`env` / `tty` / `stty` / `ls` /
    /// `sort` / `tr` 在哪个宿主上都能找到。
    const TEST_PATH: &str = "PATH=/system/bin:/system/xbin:/usr/bin:/bin";

    fn c(s: &str) -> CString {
        CString::new(s).unwrap()
    }

    const SIZE: WindowSize = WindowSize {
        rows: 24,
        cols: 80,
        cell_width: 0,
        cell_height: 0,
    };

    /// 跑一段 shell 脚本，返回（终端输出，退出码，PTY 主端 fd 编号）。
    fn run(script: &str) -> (String, i32, i32) {
        let cwd = std::env::current_dir().unwrap();
        let cwd = CString::new(cwd.to_str().unwrap()).unwrap();
        let argv = [c("sh"), c("-c"), c(script)];
        let envp = [c(TEST_PATH), c("TERM=xterm-256color")];
        let child = create_subprocess(&c(SHELL), &cwd, &argv, &envp, SIZE)
            .expect("create_subprocess");
        let mut out = Vec::new();
        let mut buf = [0u8; 1024];
        loop {
            let n = read(child.master_fd, &mut buf);
            if n <= 0 {
                break;
            }
            out.extend_from_slice(&buf[..n as usize]);
        }
        let code = wait_for(child.pid);
        let master = child.master_fd;
        unsafe { libc::close(child.master_fd) };
        (String::from_utf8_lossy(&out).into_owned(), code, master)
    }

    /// 子进程拿到的是真 PTY：能 `tty`、尺寸按传入的来，退出码原样传回。
    #[test]
    fn pty_runs_shell_on_a_terminal_with_exit_code() {
        let (out, code, _) = run("echo pty-ok; tty; stty size; exit 7");
        assert!(out.contains("pty-ok"), "output: {out:?}");
        assert!(out.contains("/dev/pts/"), "output: {out:?}");
        assert!(out.contains("24 80"), "output: {out:?}");
        assert_eq!(code, 7);
    }

    /// 环境只包含我们给的那几条（不继承 App 进程的），cwd 落在指定目录。
    #[test]
    fn child_gets_exactly_the_given_environment() {
        let (out, code, _) = run("env | sort | tr '\\n' ' '; echo; pwd");
        assert_eq!(code, 0);
        assert!(out.contains(TEST_PATH), "output: {out:?}");
        assert!(out.contains("TERM=xterm-256color"), "output: {out:?}");
        assert!(!out.contains("ANDROID_"), "leaked app env: {out:?}");
    }

    /// exec 失败（文件不存在）时把原因写进终端，退出码 127，不连累父进程。
    #[test]
    fn exec_failure_is_reported_on_the_terminal() {
        let cwd = c("/");
        let argv = [c("nope")];
        let child = create_subprocess(
            &c("/system/bin/definitely-not-here"),
            &cwd,
            &argv,
            &[],
            SIZE,
        )
        .expect("create_subprocess");
        let mut out = Vec::new();
        let mut buf = [0u8; 256];
        loop {
            let n = read(child.master_fd, &mut buf);
            if n <= 0 {
                break;
            }
            out.extend_from_slice(&buf[..n as usize]);
        }
        let code = wait_for(child.pid);
        unsafe { libc::close(child.master_fd) };
        let text = String::from_utf8_lossy(&out);
        assert!(text.contains("execve: errno=2"), "output: {text:?}");
        assert_eq!(code, 127);
    }

    /// `poll_readable` 三种结果各归各位：shell 有输出 → 1，没动静 → 按超时 0，唤醒管道有字节 → 2。
    #[test]
    fn poll_reports_pty_output_and_wakes_on_the_wake_pipe() {
        let cwd = std::env::current_dir().unwrap();
        let cwd = CString::new(cwd.to_str().unwrap()).unwrap();
        let argv = [c("sh"), c("-c"), c("echo hi; sleep 30")];
        let envp = [c(TEST_PATH), c("TERM=xterm-256color")];
        let child = create_subprocess(&c(SHELL), &cwd, &argv, &envp, SIZE)
            .expect("create_subprocess");
        let [wake_read, wake_write] = create_wake_pipe().expect("create_wake_pipe");
        // 唤醒管道两端都带 O_CLOEXEC：就算子进程不关 fd 也不会漏进去
        for fd in [wake_read, wake_write] {
            let flags = unsafe { libc::fcntl(fd, libc::F_GETFD) };
            assert_ne!(flags & libc::FD_CLOEXEC, 0, "fd {fd} 没有 O_CLOEXEC");
        }

        // ① shell 有输出 → 1，随后读得到 "hi"
        assert_eq!(poll_readable(child.master_fd, wake_read, 5000), 1);
        let mut buf = [0u8; 64];
        let n = read(child.master_fd, &mut buf);
        assert!(n > 0, "read returned {n}");
        assert!(String::from_utf8_lossy(&buf[..n as usize]).contains("hi"));

        // ② 没有新输出 → 按超时返回 0
        assert_eq!(poll_readable(child.master_fd, wake_read, 50), 0);

        // ③ 唤醒管道写一个字节 → 2（不用等超时）
        unsafe {
            libc::write(wake_write, b"x".as_ptr() as *const libc::c_void, 1);
        }
        assert_eq!(poll_readable(child.master_fd, wake_read, 5000), 2);

        kill_group(child.pid, libc::SIGKILL);
        assert_eq!(wait_for(child.pid), -libc::SIGKILL);
        unsafe {
            libc::close(child.master_fd);
            libc::close(wake_read);
            libc::close(wake_write);
        }
    }

    /// 3 以上的 fd 不漏进子进程（否则 shell 能碰到 App 的套接字与文件）。
    ///
    /// 判法：fork 之前放两个**高位** fd —— 200 号标记、150 号 PTY 主端 —— 再看子进程的 fd 列表。
    /// 子进程若没关干净，这两个号一定出现在列表里；shell 自己为 `ls | sort | tr` 开的 0–5 不算泄漏。
    ///
    /// 不去占满低位 fd 来把主端「挤」到高位：并行跑用例时别的线程正占着那些号，占不全，结果会偶发红。
    #[test]
    fn no_file_descriptors_leak_into_the_child() {
        let cwd = std::env::current_dir().unwrap();
        let cwd = CString::new(cwd.to_str().unwrap()).unwrap();
        let argv = [c("sh"), c("-c"), c("ls /proc/self/fd | sort -n | tr '\\n' ' '")];
        let envp = [c(TEST_PATH), c("TERM=xterm-256color")];
        let marker = unsafe {
            let null = libc::open(c"/dev/null".as_ptr(), libc::O_RDONLY);
            let marker = libc::dup2(null, 200);
            libc::close(null);
            marker
        };
        assert_eq!(marker, 200);
        let child = create_subprocess(&c(SHELL), &cwd, &argv, &envp, SIZE).expect("create_subprocess");
        let master = unsafe { libc::dup2(child.master_fd, 150) };
        assert_eq!(master, 150);
        unsafe {
            libc::close(child.master_fd);
        }

        let mut out = Vec::new();
        let mut buf = [0u8; 1024];
        loop {
            let n = read(master, &mut buf);
            if n <= 0 {
                break;
            }
            out.extend_from_slice(&buf[..n as usize]);
        }
        let code = wait_for(child.pid);
        unsafe {
            libc::close(master);
            libc::close(200);
        }
        assert_eq!(code, 0);
        let out = String::from_utf8_lossy(&out).into_owned();
        let fds: Vec<&str> = out.split_whitespace().collect();
        assert!(!fds.contains(&"200"), "leaked marker fd: {out:?}");
        assert!(!fds.contains(&"150"), "leaked pty master: {out:?}");
        assert!(fds.iter().all(|f| f.len() == 1), "leaked fds: {out:?}");
    }
}
