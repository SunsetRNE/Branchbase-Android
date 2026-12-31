# Branchbase ProGuard / R8 规则（2026-12-02，versionCode 409）
#
# 这里**不许**出现 `-dontobfuscate`：开 R8 的价值一半在混淆与优化，遇到问题要按反射面
# 精准 keep，而不是把整个 App 的混淆关掉。每条规则下面都写「为什么」——半年后有人想删
# 一条时，先看它守的是哪条运行期链路。
#
# 基线（`getDefaultProguardFile("proguard-android-optimize.txt")`）已经自带：
#   · `-keepclasseswithmembernames,includedescriptorclasses class * { native <methods>; }`
#   · `-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }`
#   · `-keepattributes *Annotation*,Signature,...`
# 下面仍把 JNI / JS 桥显式写一遍：它们是本仓库**自己的**契约，不能依赖 AGP 默认文件
# 将来是否继续包含同一行；重复规则对 R8 是无害的。

# ─────────────────────────────────────────────────────────────────────────────
# 一、Rust JNI（core/src/bridge/jni.rs，105 个 `extern "system"` 导出）
# ─────────────────────────────────────────────────────────────────────────────
# 导出符号名 = `Java_com_branchbase_core_RustBridge_<方法名>`，由「类名 + 方法名」拼成。
# R8 一旦把类或方法改名，`System.loadLibrary` 仍然成功，但第一次调用就是
# `UnsatisfiedLinkError` —— 编译器与单测都看不见。`includedescriptorclasses` 连参数
# 类型的类名一起保，防止重载/签名匹配出问题。
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
# RustBridge 的类名要留在崩溃栈与日志里（`RustBridge.gitPush` 这类信息是排障入口）。
# 只保类名与 native 方法名；104 个 Kotlin 包装方法仍可被 R8 内联/优化。
-keep class com.branchbase.core.RustBridge

# ─────────────────────────────────────────────────────────────────────────────
# 二、WebView `@JavascriptInterface`（README 的三个桥）
# ─────────────────────────────────────────────────────────────────────────────
# `ReadmeWebView.kt` 用 `addJavascriptInterface(obj, "BBReadme" / "BBImage" /
# "BBTranslate")` 注册，WebView 在运行期按**方法名**从 JS 回调 Java。R8 默认会删注解、
# 改方法名 → JS 调用静默失败（README 高度不报、点图无反应、翻译桥收不到），没有任何
# 异常可抓。注解是 RUNTIME 保留，`-keepattributes RuntimeVisibleAnnotations`（默认文件
# 已带）保证它能被 WebView 的反射看到。
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes RuntimeVisibleAnnotations

# ─────────────────────────────────────────────────────────────────────────────
# 三、Room（SearchCacheDatabase / PrMemoryDatabase / TaskDatabase）
# ─────────────────────────────────────────────────────────────────────────────
# room-runtime 自带 consumer rule，但这里显式落一条并写清原因：`Room.databaseBuilder`
# 在运行期用 `Class.forName("<数据库类名>_Impl")` 找实现类，所以「数据库类名」与生成的
# `_Impl` 类名都不能改（`_Impl` 继承数据库类，`extends` 匹配是传递的）。
# 实体字段/DAO 方法由 KSP 生成代码直接调用，不靠反射，混淆不影响。
-keep class * extends androidx.room.RoomDatabase { void <init>(); }

# ─────────────────────────────────────────────────────────────────────────────
# 四、栈与 mapping
# ─────────────────────────────────────────────────────────────────────────────
# 混淆后崩溃栈里的类名/方法名要能靠 `mapping.txt` 还原；行号与源文件名本身不是秘密，
# 保留它们让「哪个文件哪一行」直接可读（mapping.txt 由 CI 归档，见 BUILD-NOTES §十一）。
-keepattributes SourceFile,LineNumberTable

# ─────────────────────────────────────────────────────────────────────────────
# 五、Shizuku 用户服务（静默安装）
# ─────────────────────────────────────────────────────────────────────────────
# 用户服务进程由 Shizuku / Stellar 按**类名**从 APK 里加载（不走 App 的入口），
# R8 改名或裁掉就起不来；两个构造（无参 / 带 Context）也都要留着。
-keep class com.branchbase.core.update.ShizukuUserService { *; }

# ─────────────────────────────────────────────────────────────────────────────
# 六、终端接线（任务页 ↔ 终端会话）
# ─────────────────────────────────────────────────────────────────────────────
# `BranchbaseApp` 按**类名**装 `TerminalTaskGlue`（不带 `:terminal` 的包里这个类不存在，装配跳过）。
# R8 一旦把它改名或裁掉，带终端的包（perfBeta / `-Pbranchbase.terminal=true` 的正式版）里装配会静默跳过：
# 终端会话不再进任务页。接线类只在 `src/terminal/java`（那四个通道 + 可选的正式版）里，不带终端的包不受影响。
-keep class com.branchbase.ui.task.TerminalTaskGlue { public static void install(android.content.Context); }
