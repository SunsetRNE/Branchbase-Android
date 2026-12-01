//! JNI 边界 panic 兜底的**源码级**钉子。
//!
//! ## 为什么钉在源码层
//!
//! `pub extern "system" fn` 不是 unwind ABI：Rust 从 1.81 起明确规定，panic 一旦跨过
//! 这种边界就是 **abort**（SIGABRT）。这不是「可能 UB」，是「一定杀进程」——
//! Kotlin 侧拿不到任何错误串，用户看到的是应用消失。
//!
//! 而 panic 的入口极多：`unwrap()` / `expect()` / 越界切片 / `Mutex` 毒化里的 `unwrap`。
//! 光靠 code review 记住「这个 2440 行的文件里 104 个函数都套了宏」不现实 ——
//! 之前的事实就是 **0 处** `catch_unwind`。所以这里直接扫 `jni.rs`：
//! 每个导出函数的函数体必须是一次 `jni_guard_string!` / `jni_guard_boolean!` 调用，
//! 任何新加的裸函数都会让这个测试失败。
//!
//! 同目录的 `JniSignatureTest`（Kotlin 侧）钉「参数表对齐」，本文件钉「panic 不出边界」，
//! 两者都只能靠源码扫描 —— 本机跑不了 aarch64-android 的 `.so`。

const JNI_SRC: &str = include_str!("../src/bridge/jni.rs");

/// 抹掉注释（可选连字符串一起抹）、**字节长度不变**的源码视图。
///
/// 扫描必须在「代码」上做：文档注释里就有一份 `pub extern "system" fn …` 的用法示例，
/// 直接扫原文会把示例当成真函数。抹成空格后偏移量与原文一一对应，
/// 取函数体时仍切原文。
///
/// 两个视图各管一件事：
/// - **保留字符串**（只抹注释）用来找 `pub extern "system" fn` —— 标记本身就含 `"system"`；
/// - **连字符串一起抹**用来配对花括号 —— 字符串里的 `{` / `}`（`format!("ERROR:{code}:…")`）
///   不能参与计数。
fn code_view(src: &str, blank_strings: bool) -> String {
    let mut out = src.as_bytes().to_vec();
    let n = out.len();
    let mut i = 0usize;
    while i < n {
        if out[i] == b'/' && i + 1 < n && out[i + 1] == b'/' {
            let mut j = i;
            while j < n && out[j] != b'\n' {
                out[j] = b' ';
                j += 1;
            }
            i = j;
        } else if out[i] == b'/' && i + 1 < n && out[i + 1] == b'*' {
            let mut j = i + 2;
            while j + 1 < n && !(out[j] == b'*' && out[j + 1] == b'/') {
                j += 1;
            }
            let end = (j + 2).min(n);
            for b in out.iter_mut().take(end).skip(i) {
                *b = b' ';
            }
            i = end;
        } else if blank_strings && out[i] == b'"' {
            let mut j = i + 1;
            while j < n {
                match out[j] {
                    b'\\' => j += 2,
                    b'"' => {
                        j += 1;
                        break;
                    }
                    _ => j += 1,
                }
            }
            let end = j.min(n);
            for b in out.iter_mut().take(end).skip(i) {
                *b = b' ';
            }
            i = end;
        } else if out[i] == b'\'' {
            // 字符字面量（`'a'` / `'\n'` / `'\''`）与生命周期（`'local`）的区分：
            // 只有「三个字节内收尾」或「转义后收尾」的才是字符字面量。
            if i + 2 < n && out[i + 2] == b'\'' {
                i += 3;
            } else if i + 3 < n && out[i + 1] == b'\\' && out[i + 3] == b'\'' {
                i += 4;
            } else {
                i += 1;
            }
        } else {
            i += 1;
        }
    }
    String::from_utf8(out).expect("抹掉注释/字符串后仍应是合法 UTF-8")
}

/// 一个导出函数的函数体（不含外层花括号）。
struct ExportFn {
    name: String,
    body: String,
}

/// 逐个导出函数取出函数体。`no_comments` / `code_only` 是两个视图，偏移量与 [JNI_SRC] 一致。
fn exported_fns(src: &str, no_comments: &str, code_only: &str) -> Vec<ExportFn> {
    let marker = "pub extern \"system\" fn ";
    let mut out = Vec::new();
    let mut from = 0usize;
    while let Some(rel) = no_comments[from..].find(marker) {
        let start = from + rel + marker.len();
        let name_end = no_comments[start..]
            .find(|c: char| !(c.is_alphanumeric() || c == '_'))
            .map(|i| start + i)
            .expect("函数名后应跟着 '('");
        let name = src[start..name_end].to_string();
        // 签名里没有花括号，第一个 '{' 就是函数体开头。
        let open = code_only[name_end..].find('{').map(|i| name_end + i).expect("找不到函数体");
        let close = matching_brace(code_only, open);
        out.push(ExportFn { name, body: src[open + 1..close].to_string() });
        from = close + 1;
    }
    out
}

/// `open` 指向 `{`，返回与之匹配的 `}` 下标（调用方已抹掉字符串与注释）。
fn matching_brace(code: &str, open: usize) -> usize {
    let mut depth = 0usize;
    for (off, b) in code.as_bytes()[open..].iter().enumerate() {
        match b {
            b'{' => depth += 1,
            b'}' => {
                depth -= 1;
                if depth == 0 {
                    return open + off;
                }
            }
            _ => {}
        }
    }
    panic!("花括号不配对：从 {open} 开始");
}

#[test]
fn every_export_body_is_wrapped_in_catch_unwind() {
    let fns = exported_fns(JNI_SRC, &code_view(JNI_SRC, false), &code_view(JNI_SRC, true));
    // 数量下限：这个文件是 JNI 导出的唯一入口，少一个都说明扫描器坏了
    // （不是「允许变少」的阈值 —— 真删函数时同步改这里，让 diff 看得见）。
    assert!(
        fns.len() >= 104,
        "JNI 导出函数只找到 {} 个（历史基线 104），扫描器可能没认出签名",
        fns.len()
    );
    for f in &fns {
        assert!(
            f.body.contains("jni_guard_string!(env, {")
                || f.body.contains("jni_guard_boolean!({"),
            "导出函数 `{}` 的函数体没有套 catch_unwind 宏 —— panic 穿出 `extern \"system\"` 是 SIGABRT，\
             整个进程会被杀。用 `jni_guard_string!(env, {{ … }})` 包住整个函数体。",
            f.name
        );
    }
}

#[test]
fn guard_macros_really_catch_panics() {
    // 防止有人把宏改成「直接执行 $body」而上面的测试仍绿。
    for needle in [
        "macro_rules! jni_guard_string",
        "macro_rules! jni_guard_boolean",
        "::std::panic::catch_unwind(::std::panic::AssertUnwindSafe(|| $body))",
        "fn panic_jstring(",
        "ERROR:INTERNAL_PANIC:",
    ] {
        assert!(JNI_SRC.contains(needle), "jni.rs 里缺少 `{needle}`");
    }
    // 两个守卫宏各自都要有 catch_unwind。
    assert!(
        JNI_SRC.matches("::std::panic::catch_unwind").count() >= 2,
        "两个守卫宏都应调用 catch_unwind"
    );
}

#[test]
fn guard_macros_cover_the_whole_body() {
    // `$body` 必须是整个函数体：宏调用之外不应再留可执行语句 ——
    // 否则「套了宏」也可能只包住一半，另一半的 panic 照样穿出去。
    for f in exported_fns(JNI_SRC, &code_view(JNI_SRC, false), &code_view(JNI_SRC, true)) {
        let trimmed = f.body.trim();
        assert!(
            trimmed.starts_with("jni_guard_string!(env, {") || trimmed.starts_with("jni_guard_boolean!({"),
            "导出函数 `{}` 的宏调用不是函数体的第一条语句",
            f.name
        );
        assert!(trimmed.ends_with("})"), "导出函数 `{}` 的宏调用没有包住整个函数体", f.name);
    }
}
