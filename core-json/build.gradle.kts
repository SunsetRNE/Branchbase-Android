plugins {
    // 纯 Kotlin（无 Compose）：与 :feature-browse / :joblogs 同款组合，不挂 compose 编译器插件。
    alias(libs.plugins.android.library)
}

/**
 * `:core-json` —— **core 收口函数的共享位置**（D6 裁决 ②，versionCode 445）。
 *
 * ## 为什么单独一个模块
 *
 * `optNonNullString`（`:app` 507 行 / 49 文件）与 `engineErrorStatus`（23 行 / 9 文件）是 401 起
 * 的**单一真源**：`optNonNullString` 是「JSON `null` 归一成空串」的唯一入口，`engineErrorStatus`
 * 是「状态码只解析一处」的唯一入口。`:feature-browse` 的解析代码（`RepositoryModels` 114 处、
 * `SearchQuery` 1 处）要用它们，而 `:feature-browse` 不能反过来依赖 `:app` —— 于是给它们一个
 * 两个模块都依赖的**最底层小模块**，而不是在功能模块里复制一份（复制会破坏单一真源，
 * `JsonNullConventionTest` 的「唯一性」扫描也会被迫放宽）。
 *
 * ## 包名口径（与 B1 / B2a / B2b / B3 相同）
 *
 * Kotlin 包名保持 `com.branchbase.core`（跨模块 split package），所以 `:app` 的 507 处
 * `import com.branchbase.core.optNonNullString` 与 23 处 `engineErrorStatus` **一行都不用改**；
 * 模块 `namespace = "com.branchbase.corejson"`（与 Kotlin 包名不同是允许的）。
 * 包名收敛推迟到 `:appLite` 批（`:ui-kit` / `:theme-api` 已在 B7c 收敛）。
 *
 * ## 本模块放什么 / 不放什么
 *
 * - 放：`JsonExt.kt`（`optNonNullString` 的两个扩展，整文件搬来）、`EngineErrorCode.kt`
 *   （**认码 + 状态码**，纯函数、无资源、无 Context），以及 `UrlExt.kt`（`encodePath` / `encodeRef`，
 *   versionCode 660 从 `:feature-browse` 挪来：`:app` 的缓存层与协作页也在用，住在浏览 UI 模块里
 *   等于让那两层反过来依赖 UI）；
 * - 不放：`EngineError.kt` 里**码 → 资源**那一半（`CODE_TABLE` 50 处 `R.string`、`engineErrorText`
 *   的 `Context` 渲染）—— 资源归壳，模块不碰 `R`。
 *
 * 依赖方向单向：`:app / :feature-browse → :core-json`（`:appLite` 以后也只依赖它）。
 * 移除步骤：删本目录 + 本行 include + 两个模块的依赖，再把三个文件移回 `app/src/main/java/com/branchbase/core/`。
 */
android {
    namespace = "com.branchbase.corejson"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 24
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // 主源集零依赖：`org.json` 由 android.jar 提供（与 :app / :translate 同口径）。
    testImplementation(libs.junit)
    // JVM 单测里 android.jar 的 org.json 是空壳（方法抛 not mocked），补真实实现
    testImplementation(libs.org.json)
}
