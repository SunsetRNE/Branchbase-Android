#!/usr/bin/env python3
"""feed-update.py —— 把发布产物写进更新清单（feed）仓库的 feed.json。

背景：App 靠一份公开的静态清单知道「有没有新版本 / 有没有公告 / 有没有重大事件」
（规格 docs/specs/update-feed-design.md §3）。清单里只有 `builds` 与 `releases` 是机器写的：
`announcements` / `events` / 各轨道的 `minSupported` 是人写的 —— 本脚本**只改**
`builds` / `releases` / 顶层 `updatedAt`，别的键一个字节都不碰。

两个子命令：
  from-release   发版流水线用：本次发布的 APK 就在工作目录里，tag / 轨道 / 版本码由调用方给。
  from-releases  手动补写用：自己找最新的正式版与 Beta 预发布，摘要取 Releases 接口的 digest。

轨道（规格 §3.3）：stable = 正式发布（build-release.yml）里的那个 APK；
prerelease = Beta 预发布（build-beta.yml）里的那个 APK。

`releases` 按 tag 存发布页正文，同一场发布的所有包共用一份；写的时候只留 `builds`
里引用到的 tag —— 否则每次 Beta 发布都会往清单里堆一份正文。

认证：`--token`，或环境变量 GH_TOKEN / GITHUB_TOKEN。读公开仓库不需要 token，写清单必须。

退出码：0 成功；1 运行期失败（缺产物 / 接口报错 / 重试耗尽）；2 参数错。
"""

import argparse
import base64
import hashlib
import json
import os
import re
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timedelta, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MATRIX = ROOT / "tools" / "build" / "variant-matrix.py"
REGISTRY = ROOT / "tools" / "build" / "variants.json"

DEFAULT_FEED_REPO = "SunsetRNE/branchbase-feed"
DEFAULT_FEED_PATH = "feed.json"
DEFAULT_FEED_BRANCH = "main"
API_BASE = "https://api.github.com"

# 时间基准固定 UTC+8（与四个 workflow 的 TZ 一致，见 docs/specs/BUILD-NOTES.md §八）
TZ_UTC8 = timezone(timedelta(hours=8))

# 轨道 → 发布页（variant-matrix.py --release）
TRACK_RELEASE = {"stable": "stable", "prerelease": "beta"}

# 标准版本号 = 工程版本号-年月日-时分-七位哈希
STANDARD_VERSION_RE = re.compile(r"^(?P<name>.+)-\d{8}-\d{4}-[0-9a-f]{7}$")
# 发布页末尾「Version info」表里的版本码（两条发版 workflow 都会追加这一行）
VERSION_CODE_RE = re.compile(r"\|\s*Version code / 版本码\s*\|\s*`(\d+)`\s*\|")
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")

EN_HEADING = "## English"
ZH_HEADING = "## 中文（权威）"
VERSION_INFO_HEADING = "### Version info / 版本信息"

TOP_LEVEL_ORDER = ("schema", "updatedAt", "releases", "builds", "announcements", "events")


class ApiError(Exception):
    def __init__(self, status, detail):
        super().__init__(f"HTTP {status}: {detail}")
        self.status = status
        self.detail = detail


def fail(message, code=1):
    print(f"❌ {message}", file=sys.stderr)
    raise SystemExit(code)


def now_iso():
    return datetime.now(TZ_UTC8).isoformat(timespec="seconds")


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def download_sha256(url):
    """接口没给 digest 时的兜底：把附件下下来现算（公开附件，不需要 token）。"""
    digest = hashlib.sha256()
    with urllib.request.urlopen(url, timeout=600) as response:
        for chunk in iter(lambda: response.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def matrix_entries(release, standard_version, registry):
    """变体注册表是单一真源：包名 / 渠道 / 签名 / 轨道 / APK 文件名都从它生成。"""
    result = subprocess.run(
        [
            sys.executable,
            str(MATRIX),
            "--target",
            "publish",
            "--release",
            release,
            "--format",
            "feed",
            "--standard-version",
            standard_version,
            "--registry",
            str(registry),
        ],
        capture_output=True,
        text=True,
    )
    if result.returncode != 0:
        fail(f"variant-matrix.py 失败：{result.stderr.strip()}")
    return json.loads(result.stdout)


class GitHub:
    """最小的 GitHub REST 客户端（只用标准库）。测试里子类化它来喂假响应。"""

    def __init__(self, token=None, api_base=API_BASE):
        self.token = token
        self.api_base = api_base.rstrip("/")

    def request(self, method, path, payload=None):
        url = path if path.startswith("http") else f"{self.api_base}{path}"
        data = None if payload is None else json.dumps(payload).encode("utf-8")
        request = urllib.request.Request(url, data=data, method=method)
        request.add_header("Accept", "application/vnd.github+json")
        request.add_header("X-GitHub-Api-Version", "2022-11-28")
        request.add_header("User-Agent", "Branchbase-feed-updater")
        if self.token:
            request.add_header("Authorization", f"Bearer {self.token}")
        if data is not None:
            request.add_header("Content-Type", "application/json")
        try:
            with urllib.request.urlopen(request, timeout=60) as response:
                return json.loads(response.read().decode("utf-8"))
        except urllib.error.HTTPError as error:
            detail = error.read().decode("utf-8", "replace")
            raise ApiError(error.code, detail[:400]) from None


def dump_feed(feed):
    """按固定的顶层顺序落盘（schema / updatedAt / releases / builds / announcements / events）。"""
    head = {key: feed[key] for key in TOP_LEVEL_ORDER if key in feed}
    head.update({key: value for key, value in feed.items() if key not in head})
    return json.dumps(head, ensure_ascii=False, indent=2) + "\n"


def read_feed(api, feed_repo, path, branch):
    """读清单仓库里的 feed.json（Contents API），返回 (解析后的字典, sha)。"""
    quoted = urllib.parse.quote(path)
    payload = api.request(
        "GET", f"/repos/{feed_repo}/contents/{quoted}?ref={urllib.parse.quote(branch)}"
    )
    if payload.get("encoding") != "base64":
        fail(f"清单 {feed_repo}:{path} 不是 base64 内容：{payload.get('encoding')}")
    try:
        feed = json.loads(base64.b64decode(payload["content"]).decode("utf-8"))
    except (KeyError, ValueError) as error:
        fail(f"清单 {feed_repo}:{path} 解析失败：{error}")
    if not isinstance(feed, dict):
        fail(f"清单 {feed_repo}:{path} 的顶层不是对象")
    return feed, payload.get("sha")


def read_feed_file(path):
    try:
        feed = json.loads(Path(path).read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        fail(f"读本地清单 {path} 失败：{error}")
    return feed, None


def write_feed(api, feed_repo, path, branch, feed, sha, message):
    content = base64.b64encode(dump_feed(feed).encode("utf-8")).decode("ascii")
    api.request(
        "PUT",
        f"/repos/{feed_repo}/contents/{urllib.parse.quote(path)}",
        {"message": message, "content": content, "sha": sha, "branch": branch},
    )


def version_code_of(entry):
    try:
        return int(entry.get("versionCode", 0))
    except (TypeError, ValueError):
        return 0


def snapshot(feed):
    return json.dumps(
        {"builds": feed.get("builds"), "releases": feed.get("releases")},
        sort_keys=True,
        ensure_ascii=False,
    )


def merge_feed(feed, updates, releases, updated_at):
    """把本次的条目合进 feed，只动 builds / releases / updatedAt。返回是否变了。

    updates: [(包名, 渠道, 轨道, 轨道内容)]；releases: {tag: 发布页条目}。
    同一条轨道只认更高的版本码（不回退）；人写的 minSupported 原样保留。
    `releases` 只留 builds 里引用到的 tag。
    """
    builds = feed.get("builds")
    if not isinstance(builds, dict):
        builds = {}
        feed["builds"] = builds
    before = snapshot(feed)
    for app_id, channel, track, entry in updates:
        build = builds.get(app_id)
        if not isinstance(build, dict):
            build = {}
        tracks = build.get("tracks")
        if not isinstance(tracks, dict):
            tracks = {}
        old = tracks.get(track)
        if isinstance(old, dict) and version_code_of(old) > version_code_of(entry):
            continue
        if isinstance(old, dict) and "minSupported" in old:
            entry = {**entry, "minSupported": old["minSupported"]}
        tracks[track] = entry
        build["channel"] = channel
        build["tracks"] = tracks
        builds[app_id] = build

    merged = feed.get("releases")
    if not isinstance(merged, dict):
        merged = {}
    merged.update(releases)
    referenced = set()
    for build in builds.values():
        if not isinstance(build, dict):
            continue
        tracks = build.get("tracks")
        if not isinstance(tracks, dict):
            continue
        for entry in tracks.values():
            if isinstance(entry, dict) and isinstance(entry.get("release"), str):
                referenced.add(entry["release"])
    feed["releases"] = {tag: merged[tag] for tag in sorted(referenced) if tag in merged}
    feed["updatedAt"] = updated_at
    return snapshot(feed) != before


def update_feed(api, feed_repo, path, branch, updates, releases, message, attempts=3):
    """读改写 feed.json。带 sha 提交；409 / 422（有人先提交了）就重新读再试。"""
    if not api.token:
        fail("写清单需要 token（--token 或 GH_TOKEN / GITHUB_TOKEN）")
    updated_at = now_iso()
    for attempt in range(1, attempts + 1):
        feed, sha = read_feed(api, feed_repo, path, branch)
        if not merge_feed(feed, updates, releases, updated_at):
            print("ℹ️ 清单已是最新，无需写入")
            return feed
        try:
            write_feed(api, feed_repo, path, branch, feed, sha, message)
        except ApiError as error:
            if error.status in (409, 422) and attempt < attempts:
                print(f"⚠️ 清单被并发修改（第 {attempt} 次），重新读取再试")
                continue
            raise
        return feed


def release_entry(repo, tag, published_at, notes):
    """发布页条目：同一场发布的所有包共用一份（正文只存一次，不按包复制）。"""
    return {
        "publishedAt": published_at,
        "notes": notes,
        "url": f"https://github.com/{repo}/releases/tag/{urllib.parse.quote(tag)}",
    }


def track_entry(repo, tag, entry, version_code, version_name, sha256, size):
    if not SHA256_RE.match(sha256 or ""):
        fail(f"{entry['file']} 的 sha256 不是 64 位小写 hex：{sha256!r}")
    return {
        "versionCode": int(version_code),
        "versionName": version_name,
        "minSupported": 0,
        "release": tag,
        "url": f"https://github.com/{repo}/releases/download/"
        f"{urllib.parse.quote(tag)}/{urllib.parse.quote(entry['file'])}",
        "size": int(size),
        "sha256": sha256,
    }


def split_notes(body):
    """发布页正文按英文区 / 中文区切开（规格 §3.2）。切不开就整页存两份。"""
    lines = (body or "").splitlines()

    def index(heading):
        for i, line in enumerate(lines):
            if line.strip() == heading:
                return i
        return None

    en_at = index(EN_HEADING)
    zh_at = index(ZH_HEADING)
    if en_at is None or zh_at is None or en_at >= zh_at:
        text = (body or "").strip()
        return {"zh": text, "en": text}
    tail_at = index(VERSION_INFO_HEADING)
    zh_end = len(lines) if tail_at is None or tail_at <= zh_at else tail_at

    def section(start, end):
        part = lines[start + 1 : end]
        while part and part[-1].strip() in ("", "---"):
            part.pop()
        return "\n".join(part).strip()

    return {"en": section(en_at, zh_at), "zh": section(zh_at, zh_end)}


def parse_version_code(body):
    match = VERSION_CODE_RE.search(body or "")
    return int(match.group(1)) if match else None


def infer_standard_version(asset_names, registry_path):
    """从附件名反推标准版本号：Branchbase-<标准版本号><apkSuffix>-<abi>.apk。

    APK 文件名里的 apkSuffix 有长有短（"" / -debug / -onnx-debug …），最长匹配优先：
    剥掉能匹配上的最长后缀，剩下的就是标准版本号。找不到返回 None。
    """
    registry = json.loads(Path(registry_path).read_text(encoding="utf-8"))
    suffixes = sorted({v["apkSuffix"] for v in registry["variants"]}, key=len, reverse=True)
    prefix, tail = "Branchbase-", f"-{registry['abi']}.apk"
    for name in asset_names:
        if not (name.startswith(prefix) and name.endswith(tail)):
            continue
        middle = name[len(prefix) : -len(tail)]
        for suffix in suffixes:
            if middle.endswith(suffix) and len(middle) > len(suffix):
                return middle[: len(middle) - len(suffix)]
    return None


def publish(args, api, updates, releases, message):
    if not updates:
        fail("没有可写入的条目")
    if args.dry_run:
        if args.feed_file:
            feed, _ = read_feed_file(args.feed_file)
        else:
            feed, _ = read_feed(api, args.feed_repo, args.feed_path, args.feed_branch)
        merge_feed(feed, updates, releases, now_iso())
        print(dump_feed(feed))
        return
    update_feed(api, args.feed_repo, args.feed_path, args.feed_branch, updates, releases, message)
    for app_id, _, track, entry in updates:
        print(f"✅ {app_id} [{track}] → versionCode {entry['versionCode']}（{entry['versionName']}）")


def cmd_from_release(args, api):
    entries = matrix_entries(TRACK_RELEASE[args.track], args.standard_version, args.registry)
    if args.notes_file:
        body = Path(args.notes_file).read_text(encoding="utf-8")
        published_at = None
    else:
        release = api.request(
            "GET", f"/repos/{args.repo}/releases/tags/{urllib.parse.quote(args.tag)}"
        )
        body = release.get("body") or ""
        published_at = release.get("published_at")
    notes = split_notes(body)
    files_dir = Path(args.files_dir)
    updates = []
    for entry in entries:
        apk = files_dir / entry["file"]
        if not apk.is_file():
            fail(f"缺发布产物 {apk}（from-release 要在 publish 节点、APK 取回之后跑）")
        updates.append(
            (
                entry["applicationId"],
                entry["channel"],
                args.track,
                track_entry(
                    args.repo,
                    args.tag,
                    entry,
                    args.version_code,
                    args.version_name,
                    sha256_file(apk),
                    apk.stat().st_size,
                ),
            )
        )
    releases = {
        args.tag: release_entry(args.repo, args.tag, published_at or now_iso(), notes)
    }
    publish(args, api, updates, releases, f"chore(feed): {args.track} {args.tag}")


def release_updates(args, api, track, tag):
    """一个 Release → 它那条轨道上的全部条目（按 tag 单体取，列表接口会低报附件）。"""
    release = api.request("GET", f"/repos/{args.repo}/releases/tags/{urllib.parse.quote(tag)}")
    assets = {a["name"]: a for a in release.get("assets") or []}
    standard_version = infer_standard_version(assets, args.registry)
    if not standard_version:
        fail(f"{tag} 的附件里找不到 Branchbase-*.apk，推不出标准版本号")
    entries = matrix_entries(TRACK_RELEASE[track], standard_version, args.registry)
    missing = [entry["file"] for entry in entries if entry["file"] not in assets]
    if missing:
        fail(f"{tag} 缺附件：{missing}")
    body = release.get("body") or ""
    version_code = parse_version_code(body)
    if version_code is None:
        fail(f"{tag} 的发布页里没有「Version code / 版本码」行，推不出版本码")
    match = STANDARD_VERSION_RE.match(standard_version)
    version_name = match.group("name") if match else standard_version.split("-")[0]
    published_at = release.get("published_at") or now_iso()
    updates = []
    for entry in entries:
        asset = assets[entry["file"]]
        digest = (asset.get("digest") or "").removeprefix("sha256:")
        if not SHA256_RE.match(digest):
            digest = download_sha256(asset["browser_download_url"])
        updates.append(
            (
                entry["applicationId"],
                entry["channel"],
                track,
                track_entry(
                    args.repo,
                    tag,
                    entry,
                    version_code,
                    version_name,
                    digest,
                    asset.get("size") or 0,
                ),
            )
        )
    releases = {tag: release_entry(args.repo, tag, published_at, split_notes(body))}
    return updates, releases


def cmd_from_releases(args, api):
    releases = api.request("GET", f"/repos/{args.repo}/releases?per_page=30")
    stable = next((r for r in releases if not r.get("prerelease") and not r.get("draft")), None)
    prerelease = next((r for r in releases if r.get("prerelease") and not r.get("draft")), None)
    if stable is None and prerelease is None:
        fail(f"{args.repo} 没有可用的 Release")
    updates = []
    release_entries = {}
    for track, release in (("stable", stable), ("prerelease", prerelease)):
        if release is not None:
            track_updates, track_releases = release_updates(args, api, track, release["tag_name"])
            updates.extend(track_updates)
            release_entries.update(track_releases)
    publish(args, api, updates, release_entries, "chore(feed): sync builds from releases")


def build_parser():
    parser = argparse.ArgumentParser(
        description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter
    )
    sub = parser.add_subparsers(dest="command", required=True)

    def common(p):
        p.add_argument("--repo", default="SunsetRNE/Branchbase-Android", help="App 仓库 owner/name")
        p.add_argument("--registry", default=str(REGISTRY))
        p.add_argument("--feed-repo", default=DEFAULT_FEED_REPO)
        p.add_argument("--feed-path", default=DEFAULT_FEED_PATH)
        p.add_argument("--feed-branch", default=DEFAULT_FEED_BRANCH)
        p.add_argument("--token", default="", help="缺省取 GH_TOKEN / GITHUB_TOKEN")
        p.add_argument("--dry-run", action="store_true", help="只打印合并后的清单，不写")
        p.add_argument("--feed-file", default="", help="--dry-run 时从本地文件读清单（不联网）")

    p = sub.add_parser("from-release", help="发版流水线：写本次发布的轨道")
    common(p)
    p.add_argument("--tag", required=True)
    p.add_argument("--track", choices=sorted(TRACK_RELEASE), required=True)
    p.add_argument("--standard-version", required=True)
    p.add_argument("--version-name", required=True)
    p.add_argument("--version-code", required=True, type=int)
    p.add_argument("--files-dir", default=".", help="APK 所在目录")
    p.add_argument("--notes-file", default="", help="发布页正文；缺省按 tag 从接口取")
    p.set_defaults(func=cmd_from_release)

    p = sub.add_parser("from-releases", help="手动补写：从 Releases 重建两条轨道")
    common(p)
    p.set_defaults(func=cmd_from_releases)
    return parser


def main():
    args = build_parser().parse_args()
    token = args.token or os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN") or ""
    api = GitHub(token)
    try:
        args.func(args, api)
    except ApiError as error:
        fail(f"GitHub 接口报错：{error}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
