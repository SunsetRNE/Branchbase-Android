#!/usr/bin/env bash
# feed-update-test.sh —— 更新清单写入脚本的行为钉子
#
# 钉住：清单条目与发布附件清单一一对应；写清单只动 builds / releases / updatedAt；
# 同一条轨道不回退、人写的 minSupported 不被覆盖；发布页正文只留被引用到的；
# 并发 409 重试；发布页正文按双语切开；标准版本号与版本码的解析。全部本地跑，不联网。

set -euo pipefail

SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
cd "$SCRIPT_DIR/../.."

fail() {
  echo "FAIL: $*" >&2
  exit 1
}

python3 tools/build/variant-matrix.py --check >/dev/null || fail "注册表不合法"

python3 - <<'PY' || fail "feed-update 的行为钉子有没过的"
import base64
import importlib.util
import json
import subprocess
import sys

spec = importlib.util.spec_from_file_location("feed_update", "tools/build/feed-update.py")
feed_update = importlib.util.module_from_spec(spec)
spec.loader.exec_module(feed_update)


def matrix(*args):
    return subprocess.run(
        [sys.executable, "tools/build/variant-matrix.py", *args],
        capture_output=True,
        text=True,
        check=True,
    ).stdout


# 1. 条目与附件清单一一对应（APK 部分），轨道由发布页决定。
for release, sv, track in (
    ("stable", "2.0.1-20261204-1450-980ca58", "stable"),
    ("beta", "2.0.1-20261204-1503-2861780", "prerelease"),
):
    entries = json.loads(
        matrix("--target", "publish", "--release", release, "--format", "feed", "--standard-version", sv)
    )
    files = matrix(
        "--target", "publish", "--release", release, "--format", "files",
        "--standard-version", sv, "--version-name", "2.0.1",
    ).split()
    apks = [f for f in files if f.endswith(".apk")]
    assert [e["file"] for e in entries] == apks, (release, entries, apks)
    assert {e["track"] for e in entries} == {track}, entries
    assert len({e["applicationId"] for e in entries}) == len(entries), entries

# 2. 发布页正文按双语切开；切不开就整页存两份。
body = (
    "<!-- 由 release-notes.sh 生成 -->\n\n## English\n\nEN body\n\n---\n\n"
    "## 中文（权威）\n\n中文正文\n\n---\n\n### Version info / 版本信息\n\n| a | b |\n"
)
notes = feed_update.split_notes(body)
assert notes == {"en": "EN body", "zh": "中文正文"}, notes
assert feed_update.split_notes("no headings") == {"zh": "no headings", "en": "no headings"}
assert feed_update.split_notes("## English\n\nonly en") == {
    "zh": "## English\n\nonly en",
    "en": "## English\n\nonly en",
}

# 3. 合并只动 builds / releases / updatedAt；同一条轨道不回退；人写的 minSupported 不被覆盖；
#    releases 只留被引用到的 tag。
feed = {
    "schema": 1,
    "updatedAt": "old",
    "releases": {
        "v1": {"publishedAt": "p1", "notes": {"zh": "旧", "en": "old"}, "url": "u1"},
        "v0": {"publishedAt": "p0", "notes": {"zh": "零", "en": "zero"}, "url": "u0"},
        "v-stale": {"publishedAt": "px", "notes": {"zh": "没人引用", "en": "unreferenced"}, "url": "ux"},
    },
    "builds": {
        "com.branchbase.beta": {
            "channel": "beta",
            "tracks": {
                "prerelease": {"versionCode": 609, "minSupported": 600, "release": "v1", "sha256": "a" * 64},
                "stable": {"versionCode": 606, "minSupported": 0, "release": "v0", "sha256": "d" * 64},
            },
        }
    },
    "announcements": [{"id": "x"}],
    "events": [],
    "extra": {"keep": True},
}


def untouched(feed):
    return json.dumps(
        {k: v for k, v in feed.items() if k not in ("builds", "releases", "updatedAt")},
        sort_keys=True,
        ensure_ascii=False,
    )


snapshot = untouched(feed)
new = {"versionCode": 610, "minSupported": 0, "release": "v2", "sha256": "b" * 64}
new_release = {"publishedAt": "p2", "notes": {"zh": "新", "en": "new"}, "url": "u2"}
assert feed_update.merge_feed(
    feed,
    [("com.branchbase.beta", "beta", "prerelease", dict(new))],
    {"v2": new_release},
    "2026-12-16T03:00:00+08:00",
) is True
assert feed["builds"]["com.branchbase.beta"]["tracks"]["prerelease"] == {**new, "minSupported": 600}
assert feed["updatedAt"] == "2026-12-16T03:00:00+08:00"
assert untouched(feed) == snapshot, "合并动了 builds / releases / updatedAt 以外的键"
# v1 被新轨道取代、v-stale 没人引用 → 都该清掉；v0 还被 stable 轨道引用 → 留着
assert feed["releases"] == {"v0": feed["releases"]["v0"], "v2": new_release}, feed["releases"]

older = dict(new, versionCode=600, release="v-old")
assert feed_update.merge_feed(
    feed,
    [("com.branchbase.beta", "beta", "prerelease", older)],
    {"v-old": {"publishedAt": "p", "notes": {"zh": "", "en": ""}, "url": "u"}},
    "later",
) is False
assert feed["builds"]["com.branchbase.beta"]["tracks"]["prerelease"]["versionCode"] == 610
assert "v-old" not in feed["releases"], "没被引用到的发布页不该留在清单里"
assert feed["builds"]["com.branchbase.beta"]["tracks"]["stable"] == {
    "versionCode": 606,
    "minSupported": 0,
    "release": "v0",
    "sha256": "d" * 64,
}

assert feed_update.merge_feed(
    feed, [("com.branchbase", "stable", "stable", dict(new))], {}, "later"
) is True
assert feed["builds"]["com.branchbase"] == {"channel": "stable", "tracks": {"stable": new}}


# 4. 读改写：并发 409 重试（别人先提交的公告不被覆盖）；无变化不提交；一直冲突就抛。
class FakeApi(feed_update.GitHub):
    def __init__(self):
        super().__init__("token")
        self.feed = {
            "schema": 1,
            "updatedAt": "old",
            "releases": {},
            "builds": {},
            "announcements": [{"id": "keep"}],
            "events": [],
        }
        self.sha = "sha-1"
        self.puts = 0
        self.conflicts = 1

    def request(self, method, path, payload=None):
        if method == "GET":
            return {
                "encoding": "base64",
                "sha": self.sha,
                "content": base64.b64encode(feed_update.dump_feed(self.feed).encode()).decode(),
            }
        self.puts += 1
        if self.conflicts > 0:
            self.conflicts -= 1
            self.feed = {
                **self.feed,
                "announcements": [{"id": "keep"}, {"id": "added-by-someone-else"}],
            }
            self.sha = "sha-2"
            raise feed_update.ApiError(409, "conflict")
        self.feed = json.loads(base64.b64decode(payload["content"]).decode())
        self.sha = f"sha-{self.puts + 2}"
        return {"content": {"sha": self.sha}}


api = FakeApi()
entry = {"versionCode": 1, "versionName": "1.0", "minSupported": 0, "release": "v1", "sha256": "c" * 64}
release = {"publishedAt": "p", "notes": {"zh": "正", "en": "body"}, "url": "u"}
result = feed_update.update_feed(
    api, "o/r", "feed.json", "main", [("com.branchbase", "stable", "stable", dict(entry))], {"v1": release}, "msg"
)
assert api.puts == 2, api.puts
assert [a["id"] for a in result["announcements"]] == ["keep", "added-by-someone-else"], result
assert result["builds"]["com.branchbase"]["tracks"]["stable"]["versionCode"] == 1
assert result["releases"] == {"v1": release}
assert list(result) == ["schema", "updatedAt", "releases", "builds", "announcements", "events"], list(result)

again = feed_update.update_feed(
    api, "o/r", "feed.json", "main", [("com.branchbase", "stable", "stable", dict(entry))], {"v1": release}, "msg"
)
assert again == result
assert api.puts == 2, "内容没变就不该再提交一次"

api.conflicts = 99
try:
    feed_update.update_feed(
        api,
        "o/r",
        "feed.json",
        "main",
        [("com.branchbase", "stable", "stable", dict(entry, versionCode=2))],
        {"v1": release},
        "msg",
    )
except feed_update.ApiError as error:
    assert error.status == 409
else:
    raise AssertionError("一直 409 应该抛 ApiError")

try:
    feed_update.update_feed(
        feed_update.GitHub(None),
        "o/r",
        "feed.json",
        "main",
        [("com.branchbase", "stable", "stable", dict(entry))],
        {"v1": release},
        "msg",
    )
except SystemExit as error:
    assert error.code == 1
else:
    raise AssertionError("没有 token 不该写清单")

# 5. 标准版本号与版本码的解析。
registry = "tools/build/variants.json"
assert feed_update.infer_standard_version(
    [
        "Branchbase-2.2.0-20261215-0037-9914301-arm64-v8a.apk",
        "Branchbase-2.2.0-20261215-0037-9914301-debug-arm64-v8a.apk",
        "signature.txt",
    ],
    registry,
) == "2.2.0-20261215-0037-9914301"
assert feed_update.infer_standard_version(
    [
        "Branchbase-2.2.7-20261216-0130-80d6834-debug-arm64-v8a.apk",
        "Branchbase-2.2.7-20261216-0130-80d6834-perfBeta-arm64-v8a.apk",
    ],
    registry,
) == "2.2.7-20261216-0130-80d6834"
assert feed_update.infer_standard_version(["signature.txt"], registry) is None
assert feed_update.parse_version_code("| Version code / 版本码 | `609` |") == 609
assert feed_update.parse_version_code("nothing") is None

print("feed-update 行为钉子全部通过")
PY

echo "✅ feed-update.py：条目与附件清单一致 / 只动 builds·releases·updatedAt / 不回退 / 保留 minSupported / 发布页正文不堆积 / 409 重试 / 双语切分 / 版本解析 均通过"
