//! 回归测试：本地 git 的三处「不报错、但做了错事」。
//!
//! 都不是「偶发失败」，而是**静默的数据丢失 / 假成功**，所以钉法必须是「造出真实仓库，
//! 跑一遍，再看工作区与 HEAD 到底变成什么」——纯函数单测钉不住这类：
//!
//! ① `pull_repo` 快进时先移 ref、再 `checkout_head(force)`：`force` 是「整棵工作树回到 HEAD」，
//!    实测连上游**根本没碰过**的脏文件也会被回滚。现在改成「先 `checkout_tree`（safe）再移 ref」。
//! ② 撤销页「撤销最近一次提交并丢弃改动」错调 `reset --hard origin/<branch>`：确认卡只披露
//!    一个提交，实际把 HEAD..origin 之间**全部未推送提交**一起删掉。
//! ③ `amend_message` 用 `repo.commit()` 传 HEAD 的父提交：libgit2 要求新提交的第一个父是
//!    当前 tip，于是 100% 返回 `-15 current tip is not the first parent`。
//!
//! 现场用**真 git** 造（`git init` / `git clone` 本地路径）：libgit2 的本地传输不需要网络与凭据，
//! 比起 `git daemon` 稳，也不会因为端口/防火墙抖动。

use std::fs;
use std::path::{Path, PathBuf};
use std::process::Command;

use branchbase_core::git;

// ────────────────────────── 临时目录 ──────────────────────────

/// 一次性目录，Drop 时删掉。核心库没有 dev-dependency，所以不为一个临时目录引 crate。
struct TempDir(PathBuf);

impl TempDir {
    fn new(tag: &str) -> Self {
        let nanos = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_nanos())
            .unwrap_or(0);
        let dir = std::env::temp_dir().join(format!("branchbase-git-{tag}-{nanos}"));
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

// ────────────────────────── git 现场 ──────────────────────────

/// 跑一次 git。身份走环境变量（引擎从不写全局 `.gitconfig`，测试也不再依赖宿主配置）。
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
        "git {args:?} 失败：{}",
        String::from_utf8_lossy(&out.stderr)
    );
    String::from_utf8_lossy(&out.stdout).trim().to_string()
}

/// 造 origin（普通仓库，1 个提交：a.txt / b.txt）+ 一份 clone。
/// 返回 (origin, 工作副本路径)；两个临时目录由调用方持有到用例结束。
fn origin_and_clone(tag: &str) -> (TempDir, TempDir, PathBuf) {
    let origin = TempDir::new(&format!("{tag}-origin"));
    git(origin.path(), &["init", "-q", "-b", "main"]);
    fs::write(origin.path().join("a.txt"), "a1\n").unwrap();
    fs::write(origin.path().join("b.txt"), "b1\n").unwrap();
    git(origin.path(), &["add", "."]);
    git(origin.path(), &["commit", "-q", "-m", "c1"]);

    let holder = TempDir::new(&format!("{tag}-clone"));
    let work = holder.path().join("repo");
    let out = Command::new("git")
        .args(["clone", "-q"])
        .arg(origin.path())
        .arg(&work)
        .output()
        .expect("clone 失败");
    assert!(
        out.status.success(),
        "clone 失败：{}",
        String::from_utf8_lossy(&out.stderr)
    );
    (origin, holder, work)
}

fn commit_file(dir: &Path, file: &str, content: &str, message: &str) {
    fs::write(dir.join(file), content).unwrap();
    git(dir, &["add", "."]);
    git(dir, &["commit", "-q", "-m", message]);
}

// ────────────────────────── ① 拉取不得吞掉未提交改动 ──────────────────────────

#[test]
fn pull_keeps_dirty_file_the_upstream_never_touched() {
    let (origin, _holder, work) = origin_and_clone("pull-keep-dirty");
    // 本地把 a.txt 改脏；上游这次只动 b.txt
    fs::write(work.join("a.txt"), "本地未提交的改动\n").unwrap();
    commit_file(origin.path(), "b.txt", "b2\n", "c2");
    let remote_head = git(origin.path(), &["rev-parse", "HEAD"]);

    git::pull_repo(work.to_str().unwrap(), None).expect("上游只动 b.txt，快进应当成功");

    assert_eq!(
        fs::read_to_string(work.join("a.txt")).unwrap(),
        "本地未提交的改动\n",
        "上游没碰过的脏文件必须原样保留（旧实现用 force 把它回滚了）"
    );
    assert_eq!(git(&work, &["rev-parse", "HEAD"]), remote_head, "HEAD 应快进到远端");
}

#[test]
fn pull_refuses_instead_of_overwriting_dirty_file() {
    let (origin, _holder, work) = origin_and_clone("pull-dirty-conflict");
    fs::write(work.join("a.txt"), "本地未提交的改动\n").unwrap();
    let head_before = git(&work, &["rev-parse", "HEAD"]);

    // 上游这次改了 a.txt —— 检出会覆盖本地的改动
    commit_file(origin.path(), "a.txt", "a2\n", "c2");

    let err = git::pull_repo(work.to_str().unwrap(), None).expect_err("会被覆盖时必须拒绝");
    assert_eq!(
        err.code(),
        Some("DIRTY_WORKTREE"),
        "应给出用户能据此行动的原因码（先提交/暂存），实际：{err}"
    );
    assert_eq!(
        fs::read_to_string(work.join("a.txt")).unwrap(),
        "本地未提交的改动\n",
        "拒绝时本地改动必须一个字都不动"
    );
    assert_eq!(git(&work, &["rev-parse", "HEAD"]), head_before, "HEAD 也不能动");
}

// ────────────────────────── ② 撤销只回退一个提交 ──────────────────────────

#[test]
fn undo_last_commit_rolls_back_exactly_one_commit() {
    let (_origin, _holder, work) = origin_and_clone("undo-one");
    let c1 = git(&work, &["rev-parse", "HEAD"]);

    commit_file(&work, "a.txt", "a2\n", "c2");
    let c2 = git(&work, &["rev-parse", "HEAD"]);
    commit_file(&work, "a.txt", "a3\n", "c3");

    git::reset_hard_to_parent(work.to_str().unwrap()).expect("应能撤销最近一次提交");

    assert_eq!(git(&work, &["rev-parse", "HEAD"]), c2, "只应撤销 c3");
    assert_ne!(
        git(&work, &["rev-parse", "HEAD"]),
        c1,
        "不能一路追到 origin/c1（旧实现是 reset --hard origin，会删光所有未推送提交）"
    );
    assert_eq!(fs::read_to_string(work.join("a.txt")).unwrap(), "a2\n", "工作区应同步到 c2");
}

#[test]
fn undo_last_commit_reports_no_parent_on_initial_commit() {
    let (_origin, _holder, work) = origin_and_clone("undo-initial");
    let head_before = git(&work, &["rev-parse", "HEAD"]);

    let err = git::reset_hard_to_parent(work.to_str().unwrap())
        .expect_err("初始提交没有父提交，必须拒绝而不是把仓库清空");
    assert_eq!(err.code(), Some("NO_PARENT_COMMIT"), "实际：{err}");
    assert_eq!(git(&work, &["rev-parse", "HEAD"]), head_before, "HEAD 不能动");
}

// ────────────────────────── ③ amend 改写而不是新建 ──────────────────────────

#[test]
fn amend_rewrites_head_instead_of_creating_a_commit() {
    let (_origin, _holder, work) = origin_and_clone("amend");
    let sha_before = git(&work, &["rev-parse", "HEAD"]);
    let tree_before = git(&work, &["rev-parse", "HEAD^{tree}"]);

    git::amend_message(work.to_str().unwrap(), "新的提交信息").expect("amend 不该失败");

    let sha_after = git(&work, &["rev-parse", "HEAD"]);
    assert_ne!(sha_after, sha_before, "改了信息，sha 必然变");
    assert_eq!(git(&work, &["rev-parse", "HEAD^{tree}"]), tree_before, "树不能变");
    assert_eq!(git(&work, &["log", "-1", "--format=%s"]), "新的提交信息");
    assert_eq!(git(&work, &["rev-list", "--count", "HEAD"]), "1", "不能多出提交");
    assert_eq!(
        git(&work, &["rev-parse", "HEAD^@"]),
        "",
        "初始提交 amend 后仍是根提交（无父）"
    );
}
