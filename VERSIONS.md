# 版本登记表

发版规矩：**每改一次功能就加一个版本号，旧包永远保留，不覆盖。**

- 构建脚本自动把产物归档到 `releases/`，文件名带版本号，已存在就报错停下
- 每次发版在下面加一行，包含版本号、versionCode、日期、改了什么

| 版本 | versionCode | 日期 | 类型 | 一句话说明 |
|---|---|---|---|---|
| 3.0.0 | 43 | 2026-12-23 | 正式 | 3.0 正式版：卡片式切页 + 自定义主题色 + beta 阶段全部修复 |
| 3.0.0-beta2 | 42 | 2026-12-23 | Beta | 修 beta1 引入的底栏胶囊不跟随（Modifier.layout 不订阅快照状态） |
| 3.0.0-beta | 41 | 2026-12-23 | Beta | 3.0 首个测试版：修右滑秒关失效、底部栏每帧重组、换文件夹不刷新、装完酷狗不更新 |
| 2.9.15 | 40 | 2026-12-23 | 修复 | 修 2.9.14 内容垂直居中（半屏空白）的回归 |
| 2.9.14 | 39 | 2026-12-23 | 界面 | 卡片式切页：子页面圆角推入可右滑返回，三个 Tab 可左右滑动 |
| 2.9.13 | 38 | 2026-12-23 | 功能 | 新增自定义主题色（手动给种子色），修好 Monet 拿不到壁纸色 |
| 2.5.4 | 11 | 2026-12-22 | 界面 | 悬浮底栏 + Miuix 搜索框 + 切页动画 |
| 2.5.2 | 10 | 2026-12-22 | 优化 | 列表改 LazyColumn，大幅提升流畅度 |
| 2.5.1 | 9 | 2026-12-22 | 功能 | 新增搜索框 |
| 2.5.0 | 8 | 2026-12-22 | 功能 | 进度条、单文件转换、全选、默认目录提示 |
| 2.4.0 | 7 | 2026-12-22 | 功能 | **酷狗 KGM v3 解密跑通了**，替换为正确的密钥流算法 |
| 2.3.1 | 6 | 2026-12-22 | 修复 | 修正酷狗文件头识别（13 字节），解不开时明确报错 |
| 2.3.0 | 5 | 2026-12-22 | 功能 | 新增音质锁定与自动抬起 |
| 2.2.0 | 4 | 2026-12-22 | 功能 | 新增 NCM / KGM / QMC 本地解密 |
| 2.1.0 | 3 | 2026-12-22 | 功能 | Hi-Res 档位显示、FFmpeg 转码 |
| 2.0.0 | 2 | 2026-12-22 | 功能 | 模块 + 独立界面合一 |
| 1.0.0 | 1 | 2026-12-20 | 初版 | 打开酷狗时自动领取每日 VIP |

> 2.5.5 – 2.9.12 是当晚连续迭代的液态玻璃 / Blur 界面，只归档了 APK，没有逐条登记。

---

## 3.0.0：正式版

3.0 是一次界面重构，功能面没有新增，但操作手感、性能和几个长期存在的 bug 一起处理了。

### 相对 2.5.4（上一个公开版本）的变化

**界面重构**

- **卡片式切页**：子页面（主题设置 / 音质设置）以圆角卡片从右侧推入，下层页面左移 20% 并压暗 24%。可从左边缘 24% 宽度起手右滑返回，拖过 62% 或快速一甩即关闭。
- **三 Tab 可滑动**：签到 / 转换 / 设置改成 `HorizontalPager`，页面跟手，底部高亮胶囊随手指连续移动。
- **液态玻璃底栏**：模糊 + 液态玻璃 + 悬浮胶囊三种效果，基于真实 `RenderEffect` 和透镜折射 shader。
- **自定义主题色**：可手动指定种子色生成调色板，绕过部分国产 ROM 没有壁纸取色接口的限制。
- **Monet 修复**：`keyColor` 从 `Color.Unspecified` 改为 `null`，系统能取壁纸色时真正生效。

**功能增强**

- 音频解密从「只有 KGM」扩展到 NCM / KGM / QMC 三大平台
- 音频转换支持 MP3 / M4A / FLAC / WAV 四种输出，FFmpeg 完成，保留标签
- 音质锁定与自动抬起

**本轮修掉的 bug**

| 问题 | 影响 |
|---|---|
| 快速右滑收卡弹回 | 拖动增量和松手速度符号不一致，甩一下反而关不掉 |
| 底部导航栏每帧重组 | 滑动进度在组合阶段读取，滑动时整条栏重算几十次 |
| 换文件夹不刷新列表 | 缓存键只认文件数量，同数量文件夹互相串 |
| 装完酷狗不更新状态 | 只检测一次，需杀进程重开 |
| 组合期写状态 + IPC | pager 让相邻页常驻组合后暴露，每次启动/滑动一次系统调用 |
| 页面垂直居中 | `HorizontalPager` 默认 `CenterVertically`，短页面浮在屏幕中间 |
| 底栏胶囊不跟随 | `Modifier.layout` 只读快照状态不订阅，胶囊永远停在原位 |

### 已知限制

- `.kgg`（v5）仍不支持，需要酷狗客户端密钥库
- NCM / QMC 解密代码来自开源实现，未用真实样本实测
- 音质锁定只改本地判定，账号无权益时服务端仍会拒绝，宿主自动回退
- 仅适配酷狗概念版 3.4.4（10860）

### 校验

- BUILD SUCCESSFUL，v2 签名通过
- 宿主原生方法 / Hi-Res 门闸 / 音质 hook 契约全过
- `aapt2 dump badging` 确认 versionName = `3.0.0`，versionCode = 43
- **未真机验证**：手感参数需装机后目测

---

## 2.9.13：自定义主题色

### 起因

壁纸是蓝色，但开了「启用 Monet 颜色」之后配色还是系统默认那一套。

### 实查结论（两个原因叠在一起）

1. **我们自己的 bug**：`ThemeController(keyColor = Color.Unspecified)` 传的是「未指定」而不是 `null`。
   Miuix 只在 `keyColor == null` 时才去读系统调色板；`Color.Unspecified` 属于非 null，
   它就拿一个无效色去生成调色板，出来几乎是中性的那套色。
2. **系统侧限制**：小米（MIUI / HyperOS）部分机型没实现壁纸取色 provider，
   即使传 `null`，`platformDynamicColors` 也只能退回系统默认色。

第 1 条这次修掉了（不自定义颜色时传 `null`，能取到壁纸色就真取）。
第 2 条改不了系统，只能用「自定义主题色」绕过去：自己给种子色，和壁纸无关。

### 实现

- `AppearanceState` 新增 `customColorEnabled` / `customColor` / `editingColor`，存 `theme_custom_color_on`、`theme_custom_color`。
- 自定义色与壁纸取色**互斥**：开一个自动关掉另一个；自定义生效期间 Monet 开关置灰。
- 调色板来源走 `MonetLight` / `MonetDark` / `MonetSystem`——只有这三个模式会读 `keyColor`。
- 取色器用 Miuix 自带 `ColorPicker`（OKLCH 三条滑杆 + alpha），下面 8 个预设色圆点；
  选中态是「主题色圆环 + 卡片底色间隙 + 色块」三层，与 Miuix 单选按钮的选中样式一致。
- 拖拽只更新 `editingColor`（色块与色值文字实时跟手），停手 180 ms 或离开页面时才重建调色板，
  避免每帧重刷整棵含模糊层的树导致卡顿。
- alpha 在拖拽回调里保留（否则滑杆会在手指下弹回），落到调色板前强制为 1：半透明种子只会算出发灰的配色。

### 校验

- 构建：`app2/build2.ps1 -Force`，BUILD SUCCESSFUL，v2 签名通过（与 2.9.12 一致）。
- 契约：宿主原生方法、Hi-Res 门闸、音质 hook 全部通过。
- DEX 抽查：`theme_custom_color_on`、`editingColor`、`applyCustomColor`、`persistCustomColor`、`ColorPickerKt` 都在 classes2.dex。
- **未做真机验证**：本机无 adb，配色观感需要装机后目测。

---

## 2.9.14：卡片式切页

### 起因

参考视频（KernelSU 那套）的页面切换是「卡片推入」：新页面带圆角从右边滑进来，下面那页不动只是被压暗、往左让出一点边缘，手指能拖着走，松手按位置决定完成还是回弹。我们原来的实现是 260 ms 平移 + 淡入，没有圆角、没有投影、没有下层视差、不能跟手，看起来像「抖一下」。

### 实现

**子页面（主题设置 / 音质设置）**

- `CardPush.kt` 新增：`CardProgress`（进度状态机）+ `PushCard`（卡片容器）+ `cardBehind`（下层后退效果）。
- 卡片只圆**左侧两角**（28 dp），半径随进度线性收到 0——铺满全屏还留着圆角的话，会在四个角漏出下面那页。
- 下层用 `translationX` 左移 20% 宽度 + 22% 黑色蒙层，左边缘保持贴屏，露出的是同一页被推走的一条。
- 拖动只读进度、不重组：位移和圆角都在 `graphicsLayer` 里算，每帧只重绘一层，不碰上面的玻璃底栏和它的 shader。

**手势**

- 从卡片左侧 24% 宽度起手才算返回滑动。不是全屏可拖——里面有 Miuix 开关和取色器滑杆，它们自己就是横向拖动。
- 先等 touch slop 并检查消费，滑杆/开关吃掉手势时这边自动放弃，不会抢。
- 松手判定：速度 > 1.6/秒 直接按方向定；否则进度 < 0.62 关、否则弹回。
- 拖动用**相对增量**（`dragBy`），不是绝对进度——拖过头再拖回来不会积欠。

**三个 Tab**

- 换成 `HorizontalPager`，页面跟手，底部指示胶囊直接读 `currentPageOffsetFraction`，跟着手指连续移动，没有自己的弹簧。
- 卡片盖住时 `userScrollEnabled = false`，手势归卡片。
- 卡片开着时点底部栏 → 先关卡片，不会去滚动看不见的页。

**结构**

- 去掉 `Scaffold`，顶栏移进后退层里：不然卡片会从顶栏**下面**滑过，一眼看出是两层。
- 卡片自己加 `statusBarsPadding`，因为顶栏原来的状态栏内边距不在了。

### 走错的两条路（已回退）

- 试过给 pager 换自定义 `snapFlingBehavior`。Compose 1.13 里 `snapFlingBehavior` 要 `DecayAnimationSpec` + `AnimationSpec` 两个 spec，`rememberSnapFlingBehavior(pagerState)` 单参版写死了默认值。改半天只会更卡，直接用 pager 自带的弹簧吸附。
- 试过在卡片左缘叠一条 28 dp 透明拖动带。会盖住左上角返回箭头和第一列控件，改成在卡片自身做「起手位置判定」。

### 校验

- `build2.ps1`：BUILD SUCCESSFUL，v2 签名通过，宿主/Hi-Res/音质契约全过。
- DEX 抽查：`CardProgress`、`PushCard`、`cardBehind`、`shouldCloseCard`、`detectBackSwipe`、`HorizontalPager`、`PagerState` 均在。
- **未真机验证**：本机无 adb，手感（圆角半径、视差比例、松手阈值）需要装机后目测微调。

### 可调参数（想改手感就动这几处）

| 文件 | 常量 | 现在 | 作用 |
|---|---|---|---|
| CardPush.kt | CARD_CORNER | 28 dp | 卡片圆角 |
| CardPush.kt | PARALLAX | 0.20 | 下层左移比例 |
| CardPush.kt | SCRIM | 0.24 | 下层压暗强度 |
| CardPush.kt | FLICK | 1.6 | 甩动速度阈值 |
| CardPush.kt | CLOSE_BELOW | 0.62 | 慢放时的关闭阈值 |
| CardPush.kt | BACK_START_FRACTION | 0.24 | 起手判定宽度 |

---

## 2.9.15：修 2.9.14 的半屏空白

### 现象

签到页内容跑到了屏幕中间，上下各留一大片空白，顶栏下面什么都没有。

### 原因

`HorizontalPager` 的 `verticalAlignment` **默认是 `CenterVertically`**，不是 `Top`。

以前用 `AnimatedContent` 时内容从顶部排；换成 pager 后，页面按「垂直居中」对齐，而签到页内容比屏幕矮，于是整块被居中到屏幕中间。

### 修法

- `HorizontalPager(verticalAlignment = Alignment.Top)`。
- 页面 `Column` 加 `fillMaxSize()`——不加的话 Column 只有内容那么高，`Alignment.Top` 没有可对齐的空间，改了半天还是不生效。

转换页的 `LazyColumn` 本来就有 `fillMaxSize()`，不受影响；设置页和两个子页面同理。

---

## 3.0.0-beta：一批实测出来的修复

2.9.15 手感确认没问题，这一版只修 bug 和性能，不动外观。

### 1. 快速右滑收卡会弹回来（2.9.14 就有）

`detectBackSwipe` 里拖动增量是**取负**的（右滑 = 进度下降），但松手时把 `VelocityTracker` 的原始 x 速度直接传出去了，没取负。结果右滑甩一下拿到的是**正速度**，`shouldCloseCard` 判定「继续打开」，卡片弹回去。拖过 62% 松手能关，快速一甩反而关不掉。

修法：`onEnd(-tracker.calculateVelocity().x / widthPx)`。

### 2. 底部导航栏每帧重组

`pager.currentPageOffsetFraction` 在**组合阶段**被读了两次：
- 高亮胶囊的位移 —— `val pagePosition = ...` 写在 composable body 里
- 每个 Tab 的选中态 —— `pager.currentPageOffsetFraction in -0.5f..0.5f`

这个值每帧都变，等于滑一下整个底栏（图标、文字、模糊玻璃层）跟着重组几十次。

修法：
- 胶囊位移改在 `Modifier.layout { }` 里读，只触发布局，不触发重组。
- 选中态只用 `pager.currentPage`。它本身就是「离吸附点最近的那页」，过半自动翻转，不读 offset。

### 3. 换文件夹重新扫描，列表不刷新

```kotlin
val visibleEntries = remember(entries.size, query) { ... }
```

缓存键只用了 `entries.size`。换一个**文件数相同**的文件夹重新扫描，key 没变，界面还显示上一个文件夹的内容。

修法：键改成 `entries.toList()`（内容参与 hash）。几百个元素，开销可以忽略。

### 4. 装完酷狗回到 App 还是红条

`hostCompatible()` 只在组合时算一次，没有监听安装/卸载。常见流程「打开模块 → 看到没装 → 去装酷狗 → 切回来」会一直显示「未检测到」，只能杀进程重开。

修法：加 `PACKAGE_ADDED / REMOVED / REPLACED` 广播监听，收到就重新检测；用 `RECEIVER_NOT_EXPORTED` 注册（Android 13+ 强制要求）。

### 5. 组合期间写状态 + 调 ContentResolver（pager 之后才暴露）

```kotlin
if (outputUri == null && savedOutput != null) {
    outputUri = Uri.parse(savedOutput)          // 组合期间写状态
    outputName = DocumentFile.fromTreeUri(...)?.name   // 组合期间 IPC
}
```

这段以前无所谓，因为只有切到转换页才组合。现在 pager 用 `beyondViewportPageCount = 1` 让相邻页常驻组合，于是**每次启动、每次滑动**都会执行一次 ContentResolver IPC，还在组合期写状态（Compose 会警告，且可能造成丢帧）。

修法：`Uri.parse` 留在初始化，解析文件夹名挪进 `LaunchedEffect` + `Dispatchers.IO`。

### 6. 清理

- 删掉未使用的 `blurSupported`（`Build` 判断，早就不读了）
- 删掉 `PushCard` 里没人用的 `widthPx` 状态

### 顺带

`build2.ps1` 的版本号正则加上 `-beta` 这类后缀支持，之前只能匹配纯 `x.y.z`。

### 校验

- BUILD SUCCESSFUL，v2 签名，宿主/Hi-Res/音质契约全过。
- `aapt2 dump badging` 确认 versionName = `3.0.0-beta`，versionCode = 41。
- **未真机验证**：请重点测这五处。

### 请你重点测这几项

1. 主题设置页，从左边往右**快速一甩** —— 应该直接关掉，不再弹回
2. 三个 Tab 左右滑动 —— 应该比 2.9.15 更跟手，底栏不再卡顿
3. 转换页扫文件夹 A，再扫文件夹 B（**故意选文件数一样的**）—— 列表要刷新
4. 卸载酷狗 → 打开模块（红条）→ 装上酷狗 → 切回模块 —— 红条应该自己变绿，不用杀进程
5. 滑动切页时看有没有掉帧，尤其液态玻璃底栏开着的时候

---

## 3.0.0-beta2：修 beta1 引入的底栏胶囊不跟随

### 现象

切到「转换」页，图标和文字都正常变蓝了，但高亮胶囊还停在「签到」下面。切到哪页都不动。

### 原因（beta1 引入）

beta1 为了消掉「底部栏每帧重组」，把胶囊位移的读取从组合阶段挪进了手写的 `Modifier.layout { }`：

```kotlin
.layout { measurable, constraints ->
    val pagePosition = pager.currentPage + pager.currentPageOffsetFraction
    ...
}
```

`Modifier.layout` 只是**读**了快照状态，没有**订阅**它。页面切换时这个值确实变了，但没有任何东西通知这个修饰符重新布局，于是胶囊永远停在首次布局时的位置（0）。

对比之下，`NavTab` 的 `selected` 用的是 `pager.currentPage`，读在组合阶段，重组是正常触发的，所以文字颜色是对的——两个控件读同一个 pager，只有一个坏了，就是因为它换了读取阶段。

### 修法

改用 `Modifier.offset { IntOffset(...) }`。这是官方提供的「布局阶段延迟读取」版本：lambda 在布局阶段执行，读快照状态会正确订阅并触发重新布局，同时不引起重组。既保住了 beta1 想要的性能，又不会失灵。

```kotlin
.offset {
    val pagePosition = pager.currentPage + pager.currentPageOffsetFraction
    IntOffset((slotWidth * pagePosition).roundToPx(), 0)
}
```

代码里留了注释，明确禁止改回手写 `Modifier.layout`。

### 教训

「只在布局阶段读取状态」这件事，Compose 只对 `offset { }`、`graphicsLayer { }`、`drawBehind { }` 这类**官方 lambda 修饰符**成立——它们在内部会把读取包进 `observeReads`。自己写 `Modifier.layout` 不享受这个待遇，看起来很像但实际上是哑的。

---

## 已知问题

### 酷狗 KGM v3 解密不可用（影响 2.2.0 及以上）

酷狗概念版 3.4.4 下载的加密文件是 **KGM v3** 格式：

```
@0    13 字节魔数（与老版前 13 字节相同，后 3 字节不同）
@16   u32  头部长度 = 1024
@20   u32  格式版本 = 3
@24   u32  标志 = 1
@28   32 字节密钥材料（每个文件不同）
@60   零填充到 1024
@1024 加密音频（长度不是 16 的倍数，说明是流式变换）
```

实测验证过的结论：

| 尝试 | 结果 |
|---|---|
| music-decode 的 KGM 算法（16 字节密钥 + mask + nibble fold） | 失败 |
| 32 / 16 字节密钥切片、mask 索引全局/相对、fold 方向 | 全部失败 |
| AES-128/256 CTR、CBC、ECB | 失败 |
| ChaCha20 | 失败 |
| SM4-CTR | 失败 |
| 所有可能的数据起点（0 到 2048） | 全部失败 |

**结论**：这是酷狗未公开的新算法，开源实现（music-decode、unlock-music）都是老格式，对新版无效。

**当前行为**：2.3.1 起能正确识别该格式，解密失败时明确提示「这个版本的酷狗加密格式暂不支持」，不会产出打不开的废文件。

**绕过的办法**：同一目录下有两个能正常播放的 FLAC（不眠之夜、打上花火），说明酷狗在某些条件下下载的就是明文。调整下载音质档位可以拿到明文文件。

### 未实测项

- NCM（网易云）、QMC（QQ音乐）解密代码来自 music-decode，逻辑未改，但没有真实样本验证过
- 音质锁定的两个 hook 只做过静态契约校验（确认目标方法存在），没有真机验证效果
---

## 发版规则（重要）

**构建和发布是两件事，必须分开。**

1. **构建**：随时可以做，产物只放到本机 `Downloads\酷狗概念版自动签到\`
2. **推送 GitHub**：**必须等用户明确说「可以发了」**，不能自主决定

原因：用户要先在本机实测，确认没问题才对外发布。提前发布 = 未经测试的版本流向用户。

### 推送命令（等用户同意后执行）

```powershell
# 1. 提交并推代码
cd app2
powershell -File .\publish-github.ps1 -Token "令牌"

# 2. 创建 Release 并上传 APK
python .\create_release_294.py     # 按版本改脚本名
```