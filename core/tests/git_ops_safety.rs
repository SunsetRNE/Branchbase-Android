//! 本地 Git 剩余的「静默留坑」：revert 冲突后的仓库状态、以及代理/环境变量。
//!
//! 三条都是**停下来才会发现**的那类问题：
//!
//! ① `revert_commit` 产生冲突时，`.git/REVERT_HEAD` 会留在仓库里。本 App 没有 revert 的
//!    可视化冲突解决流（D11 边界只给 merge），所以必须回滚到执行前 —— 否则之后每次
//!    commit / merge 都会撞上「another git process seems to be running」，用户只能手动删文件。
//! ② 代理此前写进 `{dir}/branchbase-gitconfig` + `GIT_CONFIG_GLOBAL`，而 libgit2 只在
//!    `GIT_PROXY_AUTO` 时查 `http.proxy`，git2-rs 默认 `GIT_PROXY_NONE` → 代理从来没生效。
//!    现在由 `ProxyOptions` 显式传给每次 fetch/push。
//! ③ 代理与 CA 都不再改环境变量（多线程下 `setenv` 是 UB）：CA 走
//!    `GIT_OPT_SET_SSL_CERT_LOCATIONS`，代理走进程内槽位。
//!
//! 现场用**真 git** 造仓库（与 `git_safety.rs` 同一套做法）：libgit2 的本地传输不需要网络。

use std::fs;
use std::path::{Path, PathBuf};
use std::process::Command;

use branchbase_core::git;

struct TempDir(PathBuf);

impl TempDir {
    fn new(tag: &str) -> Self {
        let nanos = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_nanos())
            .unwrap_or(0);
        let dir = std::env::temp_dir().join(format!("branchbase-ops-{tag}-{nanos}"));
        fs::create_dir_all(&dir).expect("建临时目录失败");
        TempDir(dir)
    }

    fn path(&self) -> &Path {
        &self.0
    }
}

impl Drop for TempDir {
    fn drop(&mut self) {
        let _ = fs::remove_dir_all(&self.0);
    }
}

/// 跑一次 git（身份走环境变量，不写宿主全局配置）。
fn git(dir: &Path, args: &[&str]) -> String {
    let out = Command::new("git")
        .arg("-C")
        .arg(dir)
        .args(args)
        .env("GIT_AUTHOR_NAME", "Test")
        .env("GIT_AUTHOR_EMAIL", "test@example.com")
        .env("GIT_COMMITTER_NAME", "Test")
        .env("GIT_COMMITTER_EMAIL", "test@example.com")
        .output()
        .expect("跑 git 失败");
    assert!(
        out.status.success(),
        "git {args:?} 失败: {}",
        String::from_utf8_lossy(&out.stderr)
    );
    String::from_utf8_lossy(&out.stdout).trim().to_string()
}

/// 建一个「提交 A 新增文件、提交 B 修改该文件」的两提交仓库（revert A 必冲突）。
fn conflicting_repo(tag: &str) -> (TempDir, String) {
    let tmp = TempDir::new(tag);
    let dir = tmp.path();
    git(dir, &["init", "-q", "-b", "main"]);
    fs::write(dir.join("f.txt"), "a\n").unwrap();
    git(dir, &["add", "-A"]);
    git(dir, &["commit", "-q", "-m", "A: 新增 f.txt"]);
    fs::write(dir.join("f.txt"), "b\n").unwrap();
    git(dir, &["add", "-A"]);
    git(dir, &["commit", "-q", "-m", "B: 修改 f.txt"]);
    let a = git(dir, &["rev-parse", "HEAD~1"]);
    (tmp, a)
}

// ───────────────────────── ① revert 冲突不留状态 ─────────────────────────

/// reverting「新增文件」的提交、而该文件后来被改过 → modify/delete 冲突。
///
/// 断言的不是「返回了错误」，而是**仓库回到了执行前的干净状态**：
/// 没有 `REVERT_HEAD`、`repo.state() == Clean`、HEAD 没动、工作区干净、文件内容还是 B 的。
#[test]
fn revert_conflict_leaves_no_revert_head_and_restores_repo() {
    let (tmp, a) = conflicting_repo("revert");
    let dir = tmp.path();
    let head_before = git(dir, &["rev-parse", "HEAD"]);

    let err = git::revert_commit(
        dir.to_str().unwrap(),
        &a,
        "Revert \"A\"",
        "Test",
        "test@example.com",
    )
    .expect_err("撤销一个被后续修改过的新增提交必然冲突");

    assert_eq!(
        Some("REVERT_CONFLICT"),
        err.code(),
        "冲突必须带稳定码（界面据此说人话），实际: {err}"
    );

    // ① 状态彻底清干净
    let repo = git2::Repository::open(dir).unwrap();
    assert_eq!(
        git2::RepositoryState::Clean,
        repo.state(),
        "revert 冲突后不得留在 Revert 状态"
    );
    assert!(
        !repo.path().join("REVERT_HEAD").exists(),
        "REVERT_HEAD 必须被 cleanup_state() 清掉"
    );

    // ② 回到执行前：HEAD 未动、工作区干净、文件内容还是 B 的
    assert_eq!(head_before, git(dir, &["rev-parse", "HEAD"]), "HEAD 不得变动");
    assert_eq!("", git(dir, &["status", "--porcelain"]), "工作区必须恢复干净");
    assert_eq!("b", fs::read_to_string(dir.join("f.txt")).unwrap().trim());

    // ③ 之后的普通提交还能正常工作（证明没有残留中间状态）
    fs::write(dir.join("g.txt"), "c\n").unwrap();
    git(dir, &["add", "-A"]);
    git(dir, &["commit", "-q", "-m", "C: 冲突之后仍可提交"]);
    assert_eq!(git(dir, &["rev-parse", "HEAD"]).len(), 40);
}

/// 不冲突的 revert 仍然照常产出新提交（别把正常路径一起改坏）。
#[test]
fn clean_revert_still_creates_a_commit() {
    let tmp = TempDir::new("revert-ok");
    let dir = tmp.path();
    git(dir, &["init", "-q", "-b", "main"]);
    fs::write(dir.join("f.txt"), "a\n").unwrap();
    git(dir, &["add", "-A"]);
    git(dir, &["commit", "-q", "-m", "A: 新增"]);
    fs::write(dir.join("h.txt"), "h\n").unwrap();
    git(dir, &["add", "-A"]);
    git(dir, &["commit", "-q", "-m", "B: 另一个文件"]);
    let before = git(dir, &["rev-parse", "HEAD"]);

    let sha = git::revert_commit(
        dir.to_str().unwrap(),
        "HEAD",
        "Revert \"B\"",
        "Test",
        "test@example.com",
    )
    .expect("无冲突的 revert 应当成功");

    assert_ne!(before, sha);
    assert_eq!(sha, git(dir, &["rev-parse", "HEAD"]));
    assert!(!dir.join("h.txt").exists(), "revert B 应当把 B 新增的文件删掉");
    let repo = git2::Repository::open(dir).unwrap();
    assert_eq!(git2::RepositoryState::Clean, repo.state(), "成功后也不得停在 revert 状态");
    assert!(
        !repo.path().join("REVERT_HEAD").exists(),
        "成功路径同样要清掉 REVERT_HEAD（不然下一次 commit/merge 被当成 revert 进行中）"
    );
}

// ───────────────────────── ①b push 拒收 → NFF ─────────────────────────

/// 真仓库把远端推领先、再从一个落后的 clone 推 → libgit2 会拒绝。
///
/// 这条钉的是「推送被拒 → 分叉决策页」整条链路：错误必须是 `NFF` 码（界面据此弹页），
/// 而不是一句「push 失败」。401 之前 `map_push_error` 只认 `non-fast-forward` 一种拼法，
/// 真机上这条链路几乎走不到。
///
/// 用**本地裸仓库**当远端（libgit2 的 file 传输不需要网络与凭据）；HTTPS/GitHub 的线上
/// 验证另列在 `VERSION-NOTES` 的待验清单里 —— 那一步需要真机。
#[test]
fn diverged_push_is_reported_as_nff() {
    let tmp = TempDir::new("push-nff");
    let root = tmp.path();

    // 远端裸仓库 + 第一个提交
    let seed = root.join("seed");
    fs::create_dir_all(&seed).unwrap();
    git(&seed, &["init", "-q", "-b", "main"]);
    fs::write(seed.join("a.txt"), "1\n").unwrap();
    git(&seed, &["add", "-A"]);
    git(&seed, &["commit", "-q", "-m", "seed"]);
    let bare = root.join("remote.git");
    git(root, &["init", "--bare", "-q", "-b", "main", bare.to_str().unwrap()]);
    git(&seed, &["push", "-q", bare.to_str().unwrap(), "main"]);

    // 两个 clone：A 抢先推一个提交；B 在旧基线上各自提交 → B 的推必然非快进
    let a = root.join("clone-a");
    let b = root.join("clone-b");
    git(root, &["clone", "-q", bare.to_str().unwrap(), a.to_str().unwrap()]);
    git(root, &["clone", "-q", bare.to_str().unwrap(), b.to_str().unwrap()]);

    fs::write(a.join("a.txt"), "a-advance\n").unwrap();
    git(&a, &["add", "-A"]);
    git(&a, &["commit", "-q", "-m", "A 抢先"]);
    git(&a, &["push", "-q", "origin", "main"]);

    fs::write(b.join("b.txt"), "b-diverged\n").unwrap();
    git(&b, &["add", "-A"]);
    git(&b, &["commit", "-q", "-m", "B 分叉"]);

    let err = git::push_repo(b.to_str().unwrap(), None, "main")
        .expect_err("远端已领先，推送必须被拒");
    assert_eq!(
        Some("NFF"),
        err.code(),
        "被拒必须归成 NFF（分叉决策页的触发信号），实际: {err}"
    );
    assert!(
        err.to_string().starts_with("nff: 推送被拒"),
        "日志锚点不许漂移，实际: {err}"
    );
}

// ───────────────────────── ② 代理：进程内槽位 ─────────────────────────

/// 代理槽位与旧文件清理（**一个用例**：两者都动进程级全局槽，拆成两个会互相抢）。
#[test]
fn proxy_slot_round_trip_and_legacy_cleanup() {
    let tmp = TempDir::new("proxy");
    let dir = tmp.path();
    let dir_s = dir.to_str().unwrap().to_string();

    // 旧版本写下的 gitconfig（含明文代理凭据）—— 新版不再读它，set_git_proxy 顺手删掉
    let legacy = dir.join("branchbase-gitconfig");
    fs::write(
        &legacy,
        "[http]\n\tsslCAInfo = /tmp/x.pem\n\tproxy = http://u:p@127.0.0.1:7890\n",
    )
    .unwrap();

    git::set_git_proxy(&dir_s, "  http://127.0.0.1:7890  ").unwrap();
    assert_eq!(
        Some("http://127.0.0.1:7890".to_string()),
        git::configured_git_proxy(),
        "代理值应去掉首尾空白后生效"
    );
    assert!(!legacy.exists(), "旧 gitconfig（含明文代理凭据）必须被删掉");

    git::set_git_proxy(&dir_s, "").unwrap();
    assert_eq!(None, git::configured_git_proxy(), "空串表示清除代理");
}

/// 只有 http(s) 代理能生效：libgit2 1.7.2 没有 SOCKS 实现，socks5:// 交进去必然连不上。
///
/// 这条同时守住「不回归」：旧版本里 socks 配置是被静默忽略的（直连可用），现在也不能
/// 把它变成「把 HTTP 请求发到 SOCKS 端口」。
#[test]
fn only_http_proxies_are_handed_to_libgit2() {
    assert_eq!(
        Some("http://127.0.0.1:7890".to_string()),
        git::libgit2_proxy_url(Some("  http://127.0.0.1:7890 "))
    );
    assert_eq!(
        Some("https://proxy.corp:8443".to_string()),
        git::libgit2_proxy_url(Some("https://proxy.corp:8443"))
    );
    assert_eq!(None, git::libgit2_proxy_url(Some("socks5://127.0.0.1:1080")));
    assert_eq!(None, git::libgit2_proxy_url(Some("   ")));
    assert_eq!(None, git::libgit2_proxy_url(None));
}

// ───────────────────────── ③ 源码级：环境变量与接线 ─────────────────────────

fn rust_sources(dir: &Path, out: &mut Vec<(PathBuf, String)>) {
    for entry in fs::read_dir(dir).expect("读目录失败") {
        let path = entry.unwrap().path();
        if path.is_dir() {
            rust_sources(&path, out);
        } else if path.extension().and_then(|e| e.to_str()) == Some("rs") {
            let text = fs::read_to_string(&path).unwrap_or_default();
            out.push((path, text));
        }
    }
}

fn core_sources() -> Vec<(PathBuf, String)> {
    let mut files = Vec::new();
    rust_sources(
        Path::new(concat!(env!("CARGO_MANIFEST_DIR"), "/src")),
        &mut files,
    );
    files
}

/// 多线程进程里改环境变量是 UB（Rust 合约）；代理与 CA 现在都有不碰环境的官方入口。
#[test]
fn sources_never_mutate_the_process_environment() {
    let mut offenders = Vec::new();
    for (path, text) in core_sources() {
        for (idx, line) in text.lines().enumerate() {
            let t = line.trim();
            if t.starts_with("//") {
                continue;
            }
            if t.contains("env::set_var(") || t.contains("env::remove_var(") {
                offenders.push(format!("{}:{}: {t}", path.display(), idx + 1));
            }
        }
    }
    assert!(
        offenders.is_empty(),
        "不得再修改进程环境变量（多线程 UB）：\n{}",
        offenders.join("\n")
    );
}

/// 每个网络选项都必须显式挂 `ProxyOptions`：漏一处，那条路径的代理就是静默失效的。
#[test]
fn every_network_option_sets_proxy_options() {
    let text = fs::read_to_string(concat!(env!("CARGO_MANIFEST_DIR"), "/src/git/mod.rs")).unwrap();
    let option_sites = text.matches("FetchOptions::new()").count() + text.matches("PushOptions::new()").count();
    let proxy_sites = text.matches("proxy_options(proxy_options())").count();
    assert!(
        option_sites >= 4,
        "网络选项构造点应当至少 4 处（clone / pull / fetch / push），实际 {option_sites}"
    );
    assert!(
        proxy_sites >= option_sites,
        "每处 FetchOptions/PushOptions 都要挂 proxy_options()：{option_sites} 个构造点，只有 {proxy_sites} 处挂了"
    );
}
