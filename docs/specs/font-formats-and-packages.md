# Branchbase 支持格式与分发包规范权威性声明

> **Branchbase Supported Font Formats & Distribution Package Specification (Normative)**
>
> **本文是规范性文档（normative）。** 实现与本文不一致，视为**实现 bug**；不允许以
> 「宽松兼容」「方便用户」为由偏离。改动本规范必须同时改实现、测试与本文件。

适用范围：设置 → 语言 → 字体 的**导入**路径 —— 裸字体文件与 `.zip` 分发包。

不适用于内置的霞鹜文楷（屏幕阅读版）：从 versionCode 408 起它不随 APK 分发，改为
「首次使用下载 + 固定 SHA-256 校验」（规格见 `BUILD-NOTES.md` §10.8、实现见
`:fonts` 模块的 `BuiltinFont.kt`）。它不占用户导入额度、不出现在导入列表里，也不走本文件的
`.zip` 白名单校验 —— 下载的是**单一固定资产**，校验的是字节数与内容哈希。

---

## 1. 裸字体文件

### 1.1 接受

| 条件 | 判定 |
|---|---|
| 容器 | sfnt：`0x00010000`（TrueType 轮廓）、`true`（旧式 sfnt 头）、`OTTO`（CFF 轮廓） |
| 必需表 | `cmap` `head` `hhea` `hmtx` `maxp` `name` `OS/2` `post`，且 `glyf`+`loca` 或 `CFF `/`CFF2` 之一 |
| 表目录 | 每张表的 `offset+length` 必须落在文件内，且不早于表目录结尾 |
| 字形 | `maxp.numGlyphs > 0` |
| 解析 | `Typeface.createFromFile` 必须成功（结构合法但 Skia 拒绝的，按不支持处理） |

### 1.2 拒绝（整份文件，不做降级）

| 输入 | 稳定原因码 |
|---|---|
| WOFF / WOFF2 | `WOFF`（提示先转 TTF/OTF，本 App 不转换） |
| TTC / OTC 字体集合 | `COLLECTION`（一个文件多套字体，选择语义未定义） |
| 非 sfnt | `NOT_SFNT` |
| 表目录越界 / 截断 | `BAD_TABLE_DIR` |
| 缺必需表 | `MISSING_TABLE`（`detail` 给表名） |
| 空壳（0 字形） | `NO_GLYPHS` |

### 1.3 上限

单个 ≤ **60 MiB**；最多 **5 个**；导入总量 ≤ **120 MiB**。内置字体不占额度。

### 1.4 图标字体

`cmap` **同时**缺 `A` 与 `a` 中的任一个 → 确认页给**警告**（不拒绝）。正文是大小写混排，
缺任一种就会出方块；是否仍然导入由用户决定。

---

## 2. `.zip` 分发包

### 2.1 为什么是 zip

系统文件选择器、传输、体积核算都直接可用；用**内容嗅探**识别（`PK\x03\x04`），不依赖扩展名
—— 扩展名可以随便改，内容不能。

### 2.2 结构（白名单，逐字节判定）

```
manifest.json                     必需，UTF-8 JSON，≤ 64 KiB
font/<name>.ttf | font/<name>.otf 必需，恰好 1 个，≤ 60 MiB
LICENSE.txt                       可选；manifest.license.file 指向它时必须存在，≤ 256 KiB
preview/<name>.png|jpg|jpeg|webp  可选，≤ 6 个，单个 ≤ 4 MiB，合计 ≤ 12 MiB
```

- 目录条目（以 `/` 结尾）允许，但只能是 `font/`、`preview/` 这两层。
- **白名单之外任何条目 → 整包拒绝**（不是忽略）。包含但不限于：
  `.html` `.htm` `.js` `.mjs` `.css` `.svg` `.xml` `.plist` `.dex` `.so` `.apk` `.jar`
  `.bat` `.sh` `.exe` 以及任何无扩展名文件。
- 条目名禁止：绝对路径、`..` 段、反斜杠、NUL、超过 128 字节。
- 加密 zip、无法识别的压缩方法、条目数 > 40、解压总量 > 72 MiB → 拒绝。

### 2.3 `manifest.json`

```json
{
  "schema": 1,
  "kind": "branchbase.fontpack",
  "name": "霞鹜文楷 屏幕阅读版",
  "version": "1.530",
  "font": {
    "path": "font/LXGWWenKaiScreen.ttf",
    "bytes": 26095590,
    "sha256": "<64 位小写十六进制>"
  },
  "license": { "id": "OFL-1.1", "url": "https://openfontlicense.org", "file": "LICENSE.txt" },
  "source": { "repo": "lxgw/LxgwWenKai-Screen", "tag": "v1.530", "href": "https://github.com/lxgw/LxgwWenKai-Screen" },
  "previews": [ { "path": "preview/01.png", "bytes": 12345, "sha256": "<64 位小写十六进制>" } ]
}
```

| 字段 | 必填 | 约束 |
|---|---|---|
| `schema` | 是 | 必须为整数 `1`；`> 1` → `SCHEMA_UNSUPPORTED`（提示升级 App）；缺省/非整数 → 拒绝 |
| `kind` | 是 | 必须为 `"branchbase.fontpack"` |
| `name` | 否 | 1..80 字符（控制字符剔除）；缺省用字体 `name` 表 |
| `version` | 否 | ≤ 32 字符 |
| `font.path` | 是 | 必须等于包内实际字体条目；形状 `font/<name>.ttf|otf` |
| `font.bytes` | 是 | 必须与实际字节数一致 |
| `font.sha256` | 是 | 必须与实际内容一致 |
| `license.id` / `license.url` | 否 | 各 ≤ 32 / 512 字符 |
| `license.file` | 否 | 若给出，必须是 `LICENSE.txt` 且包内存在 |
| `source.*` | 否 | 各 ≤ 80 / 40 / 512 字符 |
| `previews[]` | 否 | ≤ 6 项；每项 `path` 必须在 `preview/` 下且包内存在 |

未知字段**忽略**（向前兼容）；未知 `kind`、缺失 `font`、`previews` 路径越界 → 拒绝。

### 2.4 校验顺序（必须按序、早停）

1. 嗅探 zip 魔数（空 zip 也拒绝）；
2. 条目级：数量 / 单条未压缩大小 / 总量 / 加密 / 路径白名单与形状；
3. 读 `manifest.json`（≤ 64 KiB）→ `schema`、`kind`；
4. 字体条目流式写入固定临时文件，同时计算 `sha256` 与字节数，与 manifest 对账；
5. `FontInspector` 结构校验 + `Typeface.createFromFile`；
6. 预览图：按**魔数**认定 PNG / JPEG / WebP（不看扩展名），限额读入；
7. 许可文件：≤ 256 KiB，按 UTF-8 纯文本读（非法字节替换，不报错）。

任何一步失败 → 整包拒绝，临时文件立即删除。

### 2.5 生成器（把字体打成包）

```
python3 tools/fonts/pack.py  LXGWWenKaiScreen.ttf -o LXGW-WenKai-Screen.zip \
    --version 1.530 --license-id OFL-1.1 --license-url https://openfontlicense.org \
    --source-repo lxgw/LxgwWenKai-Screen --source-tag v1.530 \
    --source-url https://github.com/lxgw/LxgwWenKai-Screen \
    --license-file OFL.txt --preview shot1.png --preview shot2.png
```

- 字体名 / 许可 / 许可链接缺省从 `name` 表读（ID 1·16 / 13 / 14）；`--name` 可覆盖。
- 输入只接受 sfnt（TTF/OTF）；WOFF/WOFF2/TTC 直接报错，不做转换。
- 预览图按**魔数**认定（PNG/JPEG/WebP），≤ 6 张、单张 ≤ 4 MiB、合计 ≤ 12 MiB。
- 产物 zip 用固定时间戳（1980-01-01）写入，同样输入得到同样字节（便于对账）。
- 工具在写完后会**按本规范重新打开产物**做一遍静态校验（白名单 / 大小 / sha256），
  校验不过直接失败 —— 生成器不允许产出「App 会拒绝的包」。

---

## 3. 安全边界（静态检查，零执行）

**本 App 从不执行、解释、渲染包内提供的任何代码或标记。**

| 规则 | 说明 |
|---|---|
| 不执行 | 不加载 HTML / CSS / JS / SVG，不解析 XML / plist，不反射、不 `dlopen`、不 spawn 进程 |
| 不渲染包内 UI | 包内**没有**任何界面描述；确认页与详情页只用 App 自己的 Composable 与**纯文本** |
| 文本只当纯文本 | 字体名 / 版本 / 许可 / 来源都以 `Text` 显示；不做 Markdown、不做 HTML、不解析链接 |
| 图片只解码 | 预览图按魔数认定格式，用 `BitmapFactory` 解码，限制字节 / 像素 / 采样，绝不进 WebView |
| 不信任扩展名 | 字体看容器魔数、图片看魔数、zip 看魔数 |
| 不落盘到任意路径 | 只写固定临时文件与 `filesDir/fonts/<id>/`，文件名由内容哈希生成 |
| 整包拒绝 | 出现白名单之外的条目（尤其可执行 / 可解释文件）→ 拒绝整包，不做「只忽略这一条」 |

> 设计口径：分发包是**数据盒**，不是应用容器。任何「让包内内容参与执行」的能力都不在本规范内，
> 也不接受以后以兼容为名加进来。

---

## 4. 稳定原因码

| 码 | 含义 |
|---|---|
| `NOT_ZIP` | 不是 zip / 空 zip / 损坏 |
| `ENCRYPTED` | 加密条目 |
| `TOO_MANY_ENTRIES` | 条目数超限 |
| `ENTRY_NOT_ALLOWED` | 白名单之外或路径形状非法 |
| `ENTRY_TOO_LARGE` / `TOTAL_TOO_LARGE` | 单条 / 总量超限 |
| `MANIFEST_MISSING` / `MANIFEST_TOO_LARGE` / `MANIFEST_INVALID` | manifest 缺失 / 过大 / 语法或字段不合法 |
| `SCHEMA_UNSUPPORTED` | `schema != 1` |
| `FONT_MISSING` | 包内没有字体条目，或与 `font.path` 不符 |
| `HASH_MISMATCH` / `SIZE_MISMATCH` | 字体与 manifest 对不上 |
| `PREVIEW_INVALID` | 预览图魔数/大小不合法 |
| `LICENSE_TOO_LARGE` | 许可文件超限 |

---

## 5. 与实现的对应

| 规范条目 | 实现 |
|---|---|
| §1 裸字体 | `fonts/src/main/java/com/branchbase/core/fonts/FontInspector.kt` |
| §2 分发包 | `fonts/src/main/java/com/branchbase/core/fonts/FontPackage.kt`、`Json.kt` |
| §2.5 生成器 | `tools/fonts/pack.py` |
| §2 落盘与索引 | `fonts/src/main/java/com/branchbase/core/fonts/FontStore.kt` |
| §3 安全边界 | 上述三者 + `ui/repository/ReadmeWebView.kt`（正文只经 `@font-face` 取字体字节） |
| §4 错误码 | 界面文案映射在 `ui/settings/LanguageScreen.kt` |

**改实现的检查清单**：新格式 → 先改本文件 → 加测试 → 改实现 → 同步 `BUILD-NOTES` 与
`VERSION-NOTES`。测试真源：`FontInspectorTest`、`FontPackageTest`、`JsonTest`、`FontIndexTest`。
