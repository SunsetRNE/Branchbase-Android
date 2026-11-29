#!/usr/bin/env python3
"""ci-timing-report.py —— 把当前 workflow run 的 job 耗时写成 Markdown 摘要。

用途：GitHub Actions 的图只给节点名，时长要点开每个节点看。这个脚本在 run 结束时
调一次 jobs API，按「运行时长」排序，写进 `$GITHUB_STEP_SUMMARY`（run 首页那张卡片），
一眼能看出哪个节点慢、排队多久、失败在哪。

只做**节点级**汇总，不替代 Gradle 的 task profile：
  - 节点级：哪个 job 慢、排队/运行各多久 → 这个脚本
  - 任务级：哪个 Gradle task 慢 → `--profile` / build scan（见 BUILD-NOTES §九）

用法：
  python3 tools/build/ci-timing-report.py                  # CI 里直接跑
  python3 tools/build/ci-timing-report.py --input jobs.json # 本地用固定 JSON 验格式

环境变量：GITHUB_REPOSITORY / GITHUB_RUN_ID / GITHUB_TOKEN（或 GH_TOKEN）/
          GITHUB_API_URL（GHES，可选）/ GITHUB_STEP_SUMMARY（CI 自动给）

退出码：0（报表失败不阻断发布）；2 参数错误。
"""

import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request
from datetime import datetime, timezone

ICONS = {
    "success": "✅",
    "failure": "❌",
    "cancelled": "⚪",
    "skipped": "⏭️",
    "in_progress": "⏳",
    "queued": "⏳",
    "neutral": "➖",
}


def parse_ts(value):
    if not value:
        return None
    try:
        return datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        return None


def seconds_between(start, end):
    if not start or not end:
        return None
    return max(0, (end - start).total_seconds())


def fmt_duration(seconds):
    if seconds is None:
        return "—"
    total = int(round(seconds))
    if total < 60:
        return f"{total}s"
    minutes, sec = divmod(total, 60)
    if minutes < 60:
        return f"{minutes}m{sec:02d}s"
    hours, minutes = divmod(minutes, 60)
    return f"{hours}h{minutes:02d}m"


def bar(seconds, max_seconds, width=18):
    if not seconds or not max_seconds:
        return ""
    filled = max(1, int(round(seconds / max_seconds * width)))
    return "█" * min(width, filled)


def escape_cell(text):
    return str(text or "").replace("|", "/").replace("\n", " ").strip()


def shorten_job_name(name):
    """矩阵 job 的显示名会带一长串 matrix 值；只保留 job 前缀 + 第一个值（变体 id）。"""
    text = str(name or "")
    match = re.match(r"^(compile|package)\s+\(([^,]+),.*\)$", text)
    if match:
        return f"{match.group(1)} · {match.group(2).strip()}"
    return text


def fetch_jobs(repo, run_id, token):
    api = os.environ.get("GITHUB_API_URL", "https://api.github.com").rstrip("/")
    jobs = []
    page = 1
    while True:
        url = f"{api}/repos/{repo}/actions/runs/{run_id}/jobs?per_page=100&page={page}"
        request = urllib.request.Request(
            url,
            headers={
                "Authorization": f"Bearer {token}",
                "Accept": "application/vnd.github+json",
                "X-GitHub-Api-Version": "2022-11-28",
                "User-Agent": "branchbase-ci-timing-report",
            },
        )
        with urllib.request.urlopen(request, timeout=20) as response:
            payload = json.load(response)
        batch = payload.get("jobs", [])
        jobs.extend(batch)
        if len(batch) < 100:
            break
        page += 1
    return jobs


def load_jobs(path):
    with open(path, encoding="utf-8") as handle:
        payload = json.load(handle)
    return payload.get("jobs", payload) if isinstance(payload, dict) else payload


def build_report(jobs):
    rows = []
    for job in jobs:
        created = parse_ts(job.get("created_at"))
        started = parse_ts(job.get("started_at"))
        completed = parse_ts(job.get("completed_at"))
        queue = seconds_between(created, started)
        run = seconds_between(started, completed)
        rows.append(
            {
                "name": shorten_job_name(job.get("name") or job.get("id") or "unknown"),
                "status": job.get("status") or "",
                "conclusion": job.get("conclusion") or job.get("status") or "unknown",
                "queue": queue,
                "run": run,
                "created": created,
                "completed": completed,
            }
        )

    if not rows:
        return "## 构建耗时\n\n> jobs API 没有返回任何节点。\n"

    max_run = max((r["run"] or 0) for r in rows)
    slowest = max(rows, key=lambda r: r["run"] or 0)
    starts = [r["created"] for r in rows if r["created"]]
    ends = [r["completed"] for r in rows if r["completed"]]
    wall = seconds_between(min(starts), max(ends)) if starts and ends else None

    lines = [
        "## 构建耗时（节点级）",
        "",
        f"- **总墙钟**：{fmt_duration(wall)}（从最早排队到最晚结束）",
        f"- **节点数**：{len(rows)}",
        f"- **最慢节点**：`{escape_cell(slowest['name'])}` — {fmt_duration(slowest['run'])}"
        f"（{ICONS.get(slowest['conclusion'], '❔')} {slowest['conclusion']}）",
        "",
        "| 节点 | 排队 | 运行 | 结论 | 占墙钟 |",
        "|---|---:|---:|---|---|",
    ]

    for row in sorted(rows, key=lambda r: r["run"] or 0, reverse=True):
        name = escape_cell(row["name"])
        conclusion = row["conclusion"]
        icon = ICONS.get(conclusion, "❔")
        share = f"{row['run'] / wall * 100:.0f}%" if wall and row["run"] else "—"
        lines.append(
            f"| `{name}` | {fmt_duration(row['queue'])} | {fmt_duration(row['run'])} "
            f"| {icon} {conclusion} | {share} {bar(row['run'], max_run)} |"
        )

    lines.extend(
        [
            "",
            "> 排队 = 创建到开始（runner 调度）；运行 = 开始到结束。",
            "> 想看 Gradle task 级耗时，开 `--profile` 或 build scan（BUILD-NOTES §九）。",
            "",
        ]
    )
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", help="本地 JSON（jobs API 响应或 {jobs:[...]}）")
    parser.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY", ""))
    parser.add_argument("--run-id", default=os.environ.get("GITHUB_RUN_ID", ""))
    args = parser.parse_args()

    if args.input:
        try:
            jobs = load_jobs(args.input)
        except (OSError, json.JSONDecodeError) as exc:
            print(f"读取 --input 失败：{exc}", file=sys.stderr)
            return 2
    else:
        token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN") or ""
        if not args.repo or not args.run_id or not token:
            print(
                "缺少 GITHUB_REPOSITORY / GITHUB_RUN_ID / GITHUB_TOKEN；跳过耗时汇总",
                file=sys.stderr,
            )
            return 0
        try:
            jobs = fetch_jobs(args.repo, args.run_id, token)
        except (urllib.error.URLError, TimeoutError, json.JSONDecodeError) as exc:
            # 报表是观测，不是门禁：API 抖动不该让发布变红。
            print(f"jobs API 读取失败，跳过耗时汇总：{exc}", file=sys.stderr)
            return 0

    report = build_report(jobs)
    print(report)
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as handle:
            handle.write(report + "\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
