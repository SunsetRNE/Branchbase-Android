# Branchbase

[![Release](https://img.shields.io/github/v/release/SunsetRNE/Branchbase-Android?include_prereleases&sort=semver&label=release)](https://github.com/SunsetRNE/Branchbase-Android/releases)
[![CI](https://img.shields.io/github/actions/workflow/status/SunsetRNE/Branchbase-Android/ci.yml?branch=main&label=ci)](https://github.com/SunsetRNE/Branchbase-Android/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-MIT-blue)](LICENSE)
[![Platform](https://img.shields.io/badge/platform-Android%207.0%2B-3ddc84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7f52ff?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Rust](https://img.shields.io/badge/core-Rust-dea584?logo=rust&logoColor=white)](https://www.rust-lang.org)
[![Stars](https://img.shields.io/github/stars/SunsetRNE/Branchbase-Android)](https://github.com/SunsetRNE/Branchbase-Android/stargazers)
[![Downloads](https://img.shields.io/github/downloads/SunsetRNE/Branchbase-Android/total)](https://github.com/SunsetRNE/Branchbase-Android/releases)

**A third-party GitHub client for Android.** Jetpack Compose UI on top of a Rust core
(OAuth, the GitHub API, libgit2, HTML parsing) over JNI.

> **Chinese is the authoritative language.** The full documentation —
> [`README.zh.md`](README.zh.md) and everything under [`docs/specs/`](docs/specs/) — is written in
> Chinese, maintained first, and wins whenever the two differ. This page is a compact
> showcase for external readers; it intentionally does not duplicate the specs.

## ⚠️ Read this first: as of v2.3.2 this is still a half-finished project

**The project still has a lot of shortcomings.** It is, quite plainly, a makeshift, half-finished
build: many details can only be settled with feedback from everyday use and data from a wide range
of devices. **If you use it, please report the small problems you run into.**

What is known to be coming next:

1. **Localization.** Progress stalled after the first version "flopped"; a workable approach and the
   details around it are still being worked out.
2. **Glass-styled workbench side rail and its fallback.** The glass rendering is not available on
   some devices, and how to degrade gracefully is still under serious consideration: fail silently,
   make it visible in the logs, or lock the feature on older devices? **Not decided yet.**
3. **Editor.** The current editor is missing far too much, so writing an engine of our own is under
   consideration — the existing engine would be dropped and its APIs removed.
4. **Interaction and UI details.** The developer is still working through interaction logic, mutually
   exclusive states and UI details; better ideas are welcome as
   [issues](https://github.com/SunsetRNE/Branchbase-Android/issues) or PRs.

## Known unfixed issues (temporary log)

> Kept here temporarily since 2026-12-27: each entry states only the problem and what it looks like,
> and is deleted once it is fixed. No fix is written down before the root cause is confirmed; the
> per-version investigation history is in [`docs/specs/VERSION-NOTES.md`](docs/specs/VERSION-NOTES.md).

### File page · editor

1. **The status row is too tall — halve its height** (2026-12-27, marked by the user on a screenshot).
   Where: `FileEditorStatusBar` (`app/src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt`) —
   the row with file name / line / column / encoding / line ending / word wrap; 4.dp padding top and
   bottom, 12.sp text.
2. **The "line" and "column" readouts are inaccurate** (2026-12-27, reported by the user; which case is
   inaccurate has not been specified yet).
   Lead (unconfirmed): the numbers come from the editor's caret (`EditorController.cursorLine` /
   `cursorColumn`); in the Markdown preview the editor is hidden and read-only (`alpha(0f)` +
   `readOnly`), yet the row still shows its caret position, so it does not follow what is on screen.

## Download

| Channel | Package | Signing | Where |
|---|---|---|---|
| **Stable** | `com.branchbase` | release key | [Releases](https://github.com/SunsetRNE/Branchbase-Android/releases) |
| **Beta** | `com.branchbase.beta` | shared beta key | Releases, entries marked **Pre-release** |
| **Perf** | `com.branchbase.perf` | shared beta key | same Pre-release; non-debuggable, for performance work |
| **Dev** | `com.branchbase.dev` | shared beta key | same Pre-release |
| **Test** | `com.branchbase.test` | shared beta key | same Pre-release |

> **Full test matrix (since 2026-11-24): five channels, five independent application ids**, so all of
> them install side by side — data, sign-in state and notifications stay isolated. Stable keeps
> `com.branchbase` so existing users are not switched to a "new app".
> Betas up to 1.4.9 used `com.branchbase`; from this release Beta is `com.branchbase.beta`
> (the old Beta is a separate app and can be uninstalled).

- Platform: Android 7.0+ (`minSdk 24`), phones and tablets only.
- Self-built APKs need **your own GitHub OAuth App with Device Flow enabled** (the app only
  uses the public `client_id`; no `client_secret` is ever built in); PAT sign-in needs no app.

## Features

| | |
|---|---|
| **Sign-in** | OAuth (device flow) or Personal Access Token; multi-account |
| **Browse** | Repositories, README rendering, languages, contributors, search, notifications |
| **Write** | Three commit modes, libgit2 clone/pull/commit/push, PR / issue / release flows |
| **Extras** | Built-in downloader (resumable), image viewer, code editor, immersive translation, job logs |
| **Polish** | Liquid-glass navigation, element/page motion budget, dark theme |
| **Type** | Bundled LXGW WenKai Screen (v1.530, OFL 1.1): switchable in Settings → Language, applies to the UI and README/issue bodies; code stays monospace. **Off by default** so the choice stays with the user — to get a CI variant whose default *is* this typeface, run the workflow manually with `default_font=wenkai`. You can also import your own TTF/OTF or `.zip` font package (up to 5, statically validated and previewed before saving; see the [format specification](docs/specs/font-formats-and-packages.md)) |

## Roadmap

Directions, not release commitments. The detailed Chinese spec is in
[`docs/specs/BUILD-NOTES.md`](docs/specs/BUILD-NOTES.md) §10.6 (Chinese is authoritative).

- **Standard** — the current app; remains the default.
- **Enterprise** — the same shell plus enterprise modules (managed config, audit, policy, SSO).
  It is a separate package/module set, **not** a GitHub Enterprise subscription; it will be built
  when a real customer/environment exists.
- **Lite** — accessibility-first, with fewer features (no editor/downloader/Git/translation);
  a separate `:appLite` shell sharing the browse/search/readme modules. The first slice is an
  opt-in accessible UI profile (build-time font scaling; the default build is unchanged).
- **Custom UI profiles** — build-time feature/UI parameters per customer (`-Pcustomer=...`),
  not a flavor per customer.
- **Themes** — theme modules or resource overlays; runtime switching stays, and separate theme APKs
  exist only when branding requires them.

The variant registry (`tools/build/variants.json`) keeps this from becoming a matrix explosion:
only real combinations are listed, and adding an edition later does not rewrite the release
workflow.

## Build

```bash
./setup_android_env.sh            # ARM64 one-shot environment setup
tools/build/build-core.sh         # Rust core → app/src/main/jniLibs/arm64-v8a/libbranchbase_core.so
./gradlew assembleStandardDebug           # beta channel
./gradlew assembleStandardDev assembleStandardTrial  # side-by-side dev / test channels
```

- `main` does **not** keep `libbranchbase_core.so`; packaging tasks fail fast when it is missing,
  and the error message points to `tools/build/fetch-core.sh` (fetch a published Beta's `.so`) or
  `tools/build/build-core.sh` (rebuild). Compile and unit tests are unaffected.
- Unit tests: `./gradlew :app:testStandardDebugUnitTest :translate:testDebugUnitTest` · `cd core && cargo test`.

## Docs

| Audience | Start here |
|---|---|
| **Using it** | [`README.zh.md`](README.zh.md) · [`docs/specs/features-design.md`](docs/specs/features-design.md) |
| **Changing code** | [`docs/README.md`](docs/README.md) — the single index and filing rules (Chinese) |
| **Design / prototypes** | [`design/`](design/README.md) · [`docs/specs/prototypes/`](docs/specs/prototypes/) |
| **Audits** | [`review/`](review/README.md) |
| **What changed, and why** | [`docs/specs/VERSION-NOTES.md`](docs/specs/VERSION-NOTES.md) |
| **UI strings / translations** | [`SunsetRNE/Branchbase-i18n`](https://github.com/SunsetRNE/Branchbase-i18n) — the string corpus for 8 more languages (machine-translated, **native-speaker review welcome**); its `tools/sync.py` drops the files into `res/values-*/` |

## License

MIT — see [`LICENSE`](LICENSE). Third-party components are declared in
[`THIRD-PARTY-NOTICES.md`](THIRD-PARTY-NOTICES.md); one of them is **not** MIT:
libgit2 (GPL-2.0 with linking exception). The “Branchbase” name and
icon are not covered by MIT — forks should use their own.
