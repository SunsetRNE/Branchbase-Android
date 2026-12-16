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

## ⚠️ Read this first: v2.3.0 ships a large batch of experimental features

v2.3.0 (2026-12-16) promotes the whole 2.2.1–2.2.8 test line to stable in one go, and **every
feature in that batch is still experimental**. The following have **only passed automated tests —
they have not been verified on real devices**:

- The reworked account-token validation and renewal chain
- The fix for "cancelling a clone used to hang"
- Update notifications and major-event push notifications
- Silent install via Shizuku / Stellar

The file page's three view modes (Markdown preview / code / plain text) with syntax highlighting,
in-app updates and the other 2.2.x features have only had partial on-device walkthroughs.
The eight non-Chinese/non-English UI languages are machine-translated drafts
(corpus: [SunsetRNE/Branchbase-i18n](https://github.com/SunsetRNE/Branchbase-i18n); native-speaker review welcome).

**Why it ships this way:** the project has a single maintainer. There are too many device and OS
combinations to test in time, and the developer easily adapts to problems in their own app — after
using it every day, you stop noticing them. So most of these will be found by you, not by us:

- If something looks wrong, reads awkwardly or hangs, please
  [open an issue](https://github.com/SunsetRNE/Branchbase-Android/issues) with your device model,
  OS version, steps to reproduce and a screenshot (the zip from **Settings → Logs → Export** helps most).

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
[`THIRD-PARTY-NOTICES.md`](THIRD-PARTY-NOTICES.md); two of them are **not** MIT:
Sora Editor (LGPL-2.1) and libgit2 (GPL-2.0 with linking exception). The “Branchbase” name and
icon are not covered by MIT — forks should use their own.
