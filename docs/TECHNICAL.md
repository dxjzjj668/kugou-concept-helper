# 酷狗概念助手 · 技术说明与开发记录

本文档面向开发者与后续维护者，集中保留实现原理、验证依据、内测演进与踩坑记录。面向普通用户的简洁说明见 [README.md](../README.md) 与 [CHANGELOG.md](../CHANGELOG.md)。

---

## 1. 基础架构与契约

- 模块包名：`com.dxjzjj.kgconcept.autosign`
- 作用域：`com.kugou.android.lite`（仅适配酷狗概念版 `3.4.4` / `10860`）
- 目标平台：`minSdk 26`；3.0.0 编译目标 `compileSdk 37.2`（JDK 21 / Gradle 9.6.0 / AGP 9.4.1）
- 双形态打包：同一个 APK 同时是 LSPosed 模块与独立管理 App，包名与签名一致，可覆盖安装
- 跨进程设置双通道：
  1. `XSharedPreferences("com.dxjzjj.kgconcept.autosign", "kg_concept_settings")`
  2. 降级通道：`ContentResolver.call(content://com.dxjzjj.kgconcept.autosign.settings, ...)`
- 构建期契约校验：`module/verify_contract.py` 自动核对宿主原生方法、奖励 URL、Hi-Res 门闸、音质 hook 目标与 `compileOnly` Xposed API 边界

---

## 2. 自动签到（1.0.0 起）

- 挂钩入口：`MainHook`（`Application.onCreate` / `Activity.onResume`）
- 原生调用链：`com.kugou.android.app.businessactivity.a.b` 无参构造 + `a()Lrx/e;`（RxJava 订阅，25s 超时）
- 去重策略：按账号 + 北京时间日期去重；不保存账号令牌，酷狗侧仅留一条无 token 日期记录（`kg_concept_auto_sign`）

---

## 3. Hi-Res 显示开关（2.1.0 起）

- 宿主 3.4.4 内部已存在 `QUALITY_HIFI_HIGH` 档位（`com.kugou.common.entity.h`），由服务端灰度开关控制显示
- 显示门闸：`com.kugou.framework.musicfees.a.b.a()Z`（读取配置键 `com.kugou.android.app.a.a.RO`）
- 模块做法：开关启用时，仅通过 `afterHookedMethod` 将 `a()Z` 返回值改为 `true`
- 边界：仅控制本地选项显示，实际码率仍由服务端按账号权益裁定

---

## 4. 音质锁定与自动抬起（2.3.0 起）

- 宿主决策链：

```java
com.kugou.android.common.utils.e.c(Context)
  = min(e.d(), EnvManager.getMaxListenQuality())
```

- 账号上限缓存在本地键 `10001`（按账号分存），会被服务端回包改低，导致自动降档
- **锁定音质**：将本地上限固定为用户目标档位，使取小逻辑不再压低选择
- **自动抬起**：播放前发现档位低于目标档时自动切到目标档
- 边界：仅修改本地判定，不修改登录态与服务端数据；无权益时服务端仍拒绝并由宿主回退

---

## 5. 音频解密与转码（2.1.0 – 2.4.0 及后续）

### 5.1 转码依赖

- 原 `com.arthenica:ffmpeg-kit-min-gpl` 已退役（404），改用维护分支 `dev.ffmpegkit-maintained:ffmpeg-kit-audio:8.1.9`（包含 lame / libvorbis / opus / shine / soxr）
- 输出格式：`MP3 (320k)` / `M4A (AAC 256k)` / `FLAC` / `WAV (16-bit PCM)` + `COPY`（保持原样，只解密不重编码）
- 保留标题、歌手、专辑、封面（`-map_metadata 0`）；同名不覆盖（生成 `name (1).ext`）

### 5.2 各格式真实可用性分级

> 「代码存在」≠「真实可用」，按验证强度区分如下：

| 格式 | 代码引入 | 真实可用 | 验证方式与依据 |
| --- | --- | --- | --- |
| 酷狗 `.kgm` / `.kgma` / `.vpr`（v3/v4） | 2.2.0 | **2.4.0 起可用** | 两个真实文件逐字节比对参考实现，SHA256 一致（v4 与 v3 同路径，暂无 v4 样本） |
| 网易云 `.ncm` | 2.2.0 | **未用真实样本验证** | `app2/e2e/make_ncm.py` 自造合规假文件往返，仅证明管线连通 |
| QQ 音乐 `.qmc*` | 2.2.0 | **未用真实样本验证** | 单测仅证明 XOR 双重应用可还原，不证明密钥与实现正确 |
| 酷狗 `.kgg`（v5） | 无 | 不支持 | 依赖客户端本机密钥库 `KGMusicV3.db` |

解密代码在 **2.4.0 之后到 3.0.0 一行未改**：
- `KgmDecryptor.java` 最后改动：`6f2f8d3`（2.4.0）
- `NcmDecryptor.java` / `QmcDecryptor.java` / `ProtectedFormat.java` 最后改动：`391e281`（项目初始化）

### 5.3 KGM v3/v4 算法修正（2.4.0）

2.2.0 – 2.3.1 使用的是 music-decode 老算法，对酷狗 3.4.4 下载的文件无效。2.3.1 只修了前 13 字节魔数识别，算法仍错。2.4.0 修正了四处根因：

| 项目 | 旧实现（错） | 正确实现（2.4.0） |
| --- | --- | --- |
| 掩码 | 78 MB `kgm.mask`（仅前 272 字节正确） | 272 字节固定表 `MEND` |
| 公钥流 | 无 | 独立密钥流 `kugou_key.xz`（压缩 94,664 B，解压 73 MiB） |
| 每文件密钥 | `header[28:44]`（16 字节） | `header[0x1C:0x2C]`（16 字节 + 补 0 凑 17 字节） |
| 算法 | 按字节流式异或 | 按 16 字节块、17 相位查表 |

容器与核心变换：

```text
@0x00   13 字节稳定魔数（第 14–16 字节随版本变化，只比对前 13 字节）
@0x10   u32 LE  头部长度 = 1024
@0x14   u32 LE  格式版本 = 3 或 4
@0x1C   16 字节每文件密钥（末位补 0 凑 17 字节）

block  = absolute / 16
column = absolute % 16
phase  = block % 17
plain  = scramble(cipher ^ ownKey[(phase*16 + column) % 17])
       ^ scramble(pub[block] ^ MEND[(phase*16 + column) % 272])
scramble(v) = v ^ ((v & 0x0F) << 4)
```

注意：`scramble` 本身是对合，但整体变换**不是自逆的**（双重应用 0/256 还原），存在真逆（256/256 还原）；分块解码必须传绝对偏移 `chunkStart`。

真实样本端到端比对（`app2/e2e/KgmE2e.java`）：

| 样本 | 输出 | 结果 |
| --- | --- | --- |
| 千本桜 `.kgm.flac` | `32,475,276` B FLAC（16 bit / 44.1 kHz / 4.2 分钟） | 与参考实现 SHA256 一致 |
| 本草纲目 `.kgm.flac` | `26,118,586` B FLAC（24 bit / 44.1 kHz / 3.5 分钟） | 与参考实现 SHA256 一致 |

实现参考：[music-geshizhuanhuan](https://github.com/HRuiCcc/music-geshizhuanhuan)（MIT），公钥流为 unlock-music 公开数据。

---

## 6. 界面架构与 2.5.0 – 3.0.0 演进细节

### 6.1 Miuix 依赖演变

- **2.0.0 – 2.4.0**：`miuix-ui-android:0.9.0` + `miuix-preference-android:0.9.0`（9 个控件：`Button`、`ButtonDefaults`、`Card`、`Scaffold`、`SmallTopAppBar`、`Text`、`ArrowPreference`、`SwitchPreference`、`MiuixTheme`）；页面切换为两个并排 `Button`，列表为 `Column` + `verticalScroll`。
- **3.0.0**：升至 `0.9.5-rc06`，新增 `InputField`、`LinearProgressIndicator`、`Checkbox`、`ColorPicker`、`FloatingNavigationBar`；新增 `miuix-blur`、`miuix-material`、`miuix-glass` 与动态 `ThemeController` + `ColorSchemeMode`。

### 6.2 内测版关键迭代（全部并入 3.0.0）

- **2.5.0（versionCode 8）**：转换页增加进度条、每行「转这个」单首转换按钮、`Checkbox(ToggleableState)` 多选与全选/取消全选、酷狗默认下载目录提示（`/storage/emulated/0/Download/KuGouLite/Music/`），并将 `TargetFormat.COPY`（保持原样）暴露到界面。
- **2.5.1（versionCode 9）**：增加搜索框与筛选勾选语义（全选跟随筛选，文案变为「全选筛选结果」；已勾选但被搜索过滤的曲目仍会转换，防误删）。
- **2.5.3（versionCode 10）**：定位并修复四处卡顿根因：
  1. `Column + verticalScroll` 全量渲染 → 改为 `LazyColumn + items(key = ...)`
  2. `selected` 线性查找 → 改 `HashSet` 语义（`O(1)`）
  3. 行渲染反复调 `DocumentFile.name`（ContentResolver IPC）→ 扫描时缓存到 `AudioEntry.name`
  4. `remember(entries.toList(), query)` 每帧整表复制 → 精简重组触发
- **2.5.4 – 2.9.12（versionCode 11 – 37）**：Miuix `InputField` 搜索框、自绘矢量图标（`ImageVector.Builder`）、`FloatingNavigationBar` 悬浮底栏、`layerBackdrop` / `drawBackdrop` 实时模糊与液态玻璃（`tools:overrideLibrary` 保持 `minSdk 26`）、拆分「设置」Tab 以及主题/音质二级页。
- **2.9.13（versionCode 38）**：自定义主题色（`AppearanceState` / `AppearanceScreen`，OKLCH `ColorPicker` + 8 预设色，拖拽停手 180ms 才重建调色板）；同时修复 `ThemeController(keyColor = Color.Unspecified)` 误传非 `null` 导致壁纸取色在支持的机型上也失效的 bug。
- **2.9.14（versionCode 39）**：新增 `CardPush.kt` 卡片推入式切页，三 Tab 改 `HorizontalPager`。可调参数：

| 常量 | 当前值 | 作用 |
| --- | --- | --- |
| `CARD_CORNER` | `28 dp` | 卡片左侧两角圆角（随进度线性收到 0） |
| `PARALLAX` | `0.20` | 下层页面左移比例 |
| `SCRIM` | `0.24` | 下层压暗蒙层强度 |
| `FLICK` | `1.6` | 甩动返回速度阈值 |
| `CLOSE_BELOW` | `0.62` | 慢放关闭阈值 |
| `BACK_START_FRACTION` | `0.24` | 左侧起手返回判定宽度（避免与滑杆/开关冲突） |

- **2.9.15（versionCode 40）**：修 `HorizontalPager` 默认 `CenterVertically` 导致的半屏空白（显式 `Alignment.Top` + 页面容器 `fillMaxSize()`）。
- **3.0.0-beta（versionCode 41）**：修快速右滑速度符号不一致、底栏在组合阶段读取 `currentPageOffsetFraction` 导致每帧重组、`remember(entries.size, query)` 导致文件数相同的文件夹不刷新、缺少 `PACKAGE_ADDED/REMOVED/REPLACED` 广播监听（`RECEIVER_NOT_EXPORTED`）、组合期调 `DocumentFile.fromTreeUri()`（移入 `LaunchedEffect` + `Dispatchers.IO`）。
- **3.0.0-beta2（versionCode 42）**：修 beta1 手写 `Modifier.layout` 不订阅快照状态导致底栏胶囊冻结，改用官方 `Modifier.offset { }`。

---

## 7. 构建与发版踩坑备忘

- **PowerShell 写 UTF-8 BOM 导致编译失败**：用脚本修改 `.java` / `.kt` / `.kts` 后务必先跑 `app2/fix-encoding.ps1` 清除 BOM。
- **PowerShell 5.1 与中文**：`.ps1` 脚本内只写纯 ASCII；创建/更新 GitHub Release 的中文 JSON 载荷统一走 Python UTF-8。
- **`git push` stderr 误判**：PowerShell 可能把 git 进度输出当成 `NativeCommandError`，判断成功与否以 `$LASTEXITCODE` 为准。
- **版本号单源与防覆盖**：`app2/build2.ps1` 仅从 `app2/app/build.gradle.kts` 读取版本号，输出到 `releases/`，已存在版本拒绝覆盖（需显式 `-Force` 或升版本号）。
- **发版纪律**：构建与推送 GitHub 分离，构建产物先在本机验证，确认后再对外发布。

---

## 8. 3.1.0：Hi-Res 选项消失的根因与修法

现象：模块里 Hi-Res 开关是开的，进酷狗也能看到 Hi-Res 档；但酷狗在后台待一会儿、或手机息屏一段时间后
再切回来，Hi-Res 选项就没了，必须回模块设置里把开关关掉再打开才恢复。

### 根因（三处，互相独立，都会导致这个现象）

1. **只挂了主进程**
   `MainHook.handleLoadPackage` 原来有一句
   `if (!TARGET.equals(param.packageName) || !TARGET.equals(param.processName)) return;`
   第二个条件把非主进程全挡掉了。酷狗概念版是多进程的（播放器等），音质列表的构建代码
   （`com.kugou.android.app.player.domain.d.b` 的 `b()V`）会在这些进程里跑；那里
   `com.kugou.framework.musicfees.a.b.a()Z` 没有被 hook，回答的自然是灰度配置里的 false。
   进程被杀后重起、或后台切到播放进程时，选项就消失了。

2. **读设置失败被当成「关闭」**
   旧 `SettingsStore.read()`：

   ```java
   Values viaPrefs = readXShared();
   if (viaPrefs != null) return viaPrefs;
   Values viaProvider = readProvider(context);
   if (viaProvider != null) return viaProvider;
   return new Values(false, false, false, "", false, false, 5);   // ← 全 false
   ```

   两条通道都失败时返回的是「Hi-Res 关闭」。而 `HiResUnlock.refresh()` 在每次 `Activity.onResume`
   都调用，模块 App 被系统冻结（HyperOS/MIUI 的省电策略常见）、Provider 冷启动慢、或 XSharedPreferences
   在 SELinux 语境下读不到时，就会读到这个「关闭」，把 `enabled` 永久改成 false —— 之后即使通道恢复了，
   也要等用户手动拨一次开关才会重新读到 true。

3. **挂钩只尝试一次、失败不重试**
   `HiResUnlock.install()` 用 `INSTALLED.compareAndSet(false, true)` 做一次性守卫，且在
   `Application.onCreate` 里只调一次。冷启动时 `com.kugou.framework.musicfees.a.b` 未必已经加载，
   `findAndHookMethod` 抛异常后守卫已经是 true，后面永不重试。

### 修法

- `MainHook`：改成只按包名判断，**所有宿主进程都加载**；用 `mainProcess` 标志让
  `AutoSignWorker` 仍然只在主进程跑（避免重复领奖）。
- `SettingsStore`：三通道顺序改为
  1. 活通道（XSharedPreferences → ContentProvider），
  2. **宿主侧镜像**（上次成功读到的值写进宿主自己的 SharedPreferences，
     宿主被杀重起也还在），
  3. 本进程上次成功读到的值，
  4. 只有以上全都没有（首次安装）才用默认值。

  并且 `readProvider` 增加了 `containsKey("hires")` 判断：Provider 返回空 Bundle 时不再被当成
  「读到了，全都是 false」。`read()` 签名保留，`defaults()` 只在真的什么都没有时使用。
- `HiResUnlock` / `QualityLock`：改成 `ensureHook()` 惰性补挂 —— 每次 `onResume` 都检查一次，
  类已加载且未挂上就挂，挂上就不再重复。用 `XposedBridge.hookMethod(declaredMethod)` 直接拿
  `Method` 对象，避免 `findAndHookMethod` 的签名匹配问题。
- 日志里会写明开关是在「启动」还是「刷新」时变成开/关的，方便以后排查。

### 验证

| 项目 | 结果 |
| --- | --- |
| 26 项单元测试（AudioProbe 10 / DecryptorSelfTest 7 / SignPolicy 4 / VersionCompare 5） | 全部通过 |
| `module/verify_contract.py`（签到协议、奖励 URL、Hi-Res 门闸、音质 hook、打包边界） | 通过 |
| `app2/e2e/verify_quality_contract.py`（4 类 6 个方法） | 通过 |
| APK 签名 v2 / 证书 DN | `CN=KGConceptAutoSign`，见下方签名说明 |

**未在真机复测**：以上全部是静态核验与单元测试；息屏 / 后台的真实场景需要装到手机上跑一遍才能确认。

### 3.1.0 的签名变更

原签名密钥 `module/.signing/module.jks` 随本地工作区清理一起被删（当时判定「GitHub 已有全部源码」），
密钥本身不进仓库，因此无法恢复。原来的证书指纹是
`95708bdfc10ff6c3af5030614ea637b4d3734cc252ceb2e501dd2bb853fff49c`，
3.1.0 起用新证书 `520f86b222d8efa3acf3a8aa0b05ea8ab4464ff563892ac6cb0ee6ee39b5e5f0`。

后果：**3.1.0 不能覆盖安装到 3.0.0 上**，必须先卸载。以后所有版本都用这把新钥匙，别再丢。

---

## 9. 3.3.0：官方切档 IPC、3.2.x 作废与全版本重签

### 9.1 音质真根因（不是「没权益」）

旧实现只在 `EnvManager.getMaxListenQuality()` 和 `com.kugou.android.common.utils.e.c(Context)` 的
返回值上动手脚，改的只是 App 读到的**数字**。宿主切档另有官方入口：

```text
com.kugou.framework.service.util.PlaybackServiceUtil.setUserSelQuality(String song, int tier, boolean userSel)
  → q() IPC → com.kugou.framework.service.c.a(String,int,boolean) → 播放服务重新拉流
```

没走这条，播放服务从未收到切档通知、仍按旧档拉流，上层却以为已是 Hi-Res → 拉流失败 →
Toast「试听歌曲下载超时，3秒后切换到下一首歌曲」（资源 `string/a5y`，与「试听歌曲无权限下载」是两条不同提示；
宿主错误码表里也没有「试听超时 = 无权益」这种码）。

3.3.0 起**不再篡改任何返回值**：唯一 hook 是 `e.c(Context)` 的 after，只读结果，
`decided < target` 且非重入时才在 `kg-quality-switch` 后台线程调上面那个官方接口，
`AtomicBoolean SWITCHING` 防重入、`lastRequested` 去重，**每首单独判断，没有任何全局/持久降档状态**。

### 9.2 3.2.x 全部作废

- 3.2.0：播放错误看门狗 `com.kugou.framework.service.g.a(PlayErrorInfo,int,int,boolean)` + `quality_blocked` + 「已暂停强制音质」。
- 3.2.1：`QualityLadder` 逐档降（5→3→2→1→0，跳过宿主没有的 4）+ 全局记住降到哪档（`quality_active_target` / `quality_active_for`）。
- 两者都建立在「账号没有 Hi-Res 权益」这个误诊上，而用户实测概念版**能听 Hi-Res**（只开显示、关掉锁定/自动抬起即正常播放）。3.3.0 已把这些状态从 `QualityLock` / `SettingsStore` / `SettingsProvider` / `QualityScreen` 里删干净，**别再按「没权益」方向做修复**。

### 9.3 全版本重签统一

原密钥随旧工作区清理丢失、无法恢复。做法是**重签不重编**：`apksigner sign` 只改签名块，代码 / 清单 / 资源不动。
`1.0.0`–`3.0.0` 共 8 个 APK 用新证书 `520f86b2…` 重签后删旧附件、重新上传替换，逐个复核
versionName / versionCode / `xposedmodule` / `assets/xposed_init`（`com.dxjzjj.kgconcept.autosign.MainHook`）。
`3.1.0` 起的新版本来就用这把新钥匙。

**只有一次要卸载**：设备上装过 **2026-12-30 之前下载**的旧证书包（`95708bdf…`）时，覆盖安装必定
`INSTALL_FAILED_UPDATE_INCOMPATIBLE`，卸载一次即可；此后从 Releases 下载的任意版本都能互相覆盖升级。

---

## 10. 3.3.1：签到文案改回「概念 VIP」

- 3.3.0 依据「宿主文案里只有畅听VIP」把 5 处「概念 VIP」改成了「畅听 VIP」，**这个结论是错的**：宿主 3.4.4 APK 里存在「概念版VIP」字样，当时检索漏了「版」字；而且 3.3.0 实测签到到账的就是**概念 VIP**，Toast 却写「畅听 VIP」，提示与实际不符。
- 3.3.1 把这 5 处全部改回「概念 VIP」：`AutoSignWorker`（Xposed 日志 + Toast）、`MainActivity`（状态卡 detail + 开关 summary）、`AboutScreen`（关于页说明）。**签到逻辑一行没动**，versionCode 47 → 48。
- 教训：文案结论要以「宿主 APK 全量字符串检索 + 实测到账」为准；做词形判断时别只搜一个后缀形态（搜「概念VIP」会漏掉「概念版VIP」）。
