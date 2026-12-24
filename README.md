# 酷狗音乐概念版助手

酷狗概念版（`com.kugou.android.lite` 3.4.4 / 10860）的 LSPosed 模块。

同一个 APK 里同时包含 **Xposed 模块** 和 **独立界面**：模块负责在酷狗进程内自动签到和音质控制，界面负责设置和本地音频处理。

当前版本 **3.0.0**。已发布的版本见 [Releases](https://github.com/dxjzjj668/kugou-concept-helper/releases)：1.0.0 / 2.0.0 / 2.1.0 / 2.2.0 / 2.3.0 / 2.3.1 / 2.4.0 / 3.0.0。

---

## 功能

### 自动签到
打开酷狗概念版时自动领取每日概念 VIP。调用宿主自带的原生领取接口，按账号和北京时间日期去重，不保存账号令牌，不修改服务端数据。

### 音质锁定
酷狗选音质时会拿「你选的档位」和「它认为账号能听的上限」取小值，上限被服务器改低时就自动降档。本模块把上限固定成你选的档位，并可在播放前把低档位抬到目标档。

> 只改本地判定。账号没有对应权益时服务端仍会拒绝该码率，宿主会自己回退。

### Hi-Res 档位显示
3.4.4 内部本来就有 `QUALITY_HIFI_HIGH` 档位，只是用灰度开关控制显示。本模块打开这个显示门闸。

> 能否真正播放仍由服务端按账号权益决定。

### 本地音频解密
| 来源 | 格式 | 状态 |
|---|---|---|
| 网易云 | `.ncm` | 已实现，未实测 |
| QQ 音乐 | `.qmc0` `.qmc2` `.qmc3` `.qmcflac` `.qmcogg` | 已实现，未实测 |
| 酷狗 | `.kgm` `.kgma` `.vpr`（含伪装成 `.flac` 的） | **v3 / v4 已实测可用** |
| 酷狗 | `.kgg`（v5） | 不支持，需要客户端密钥库 |

解密后自动还原标题、歌手、专辑、封面，并按「歌名 - 歌手」命名。

> 解密算法最后一次改动是 2.4.0（KGM）。NCM / QMC 是项目建立起原样移植的开源代码，一直没验证过真实样本，也没再改动过。

### 格式转换
MP3 / M4A / FLAC / WAV 四种输出，由 FFmpeg 完成，保留标签。冷门格式（APE、WMA、AIFF 等）自动转码。另可选「保持原样」，只解密/改扩展名，不重新编码（3.0 新增）。

### 界面（3.0 重做）
2.0.0 起界面就用 [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix)（小米 HyperOS 的 Compose 组件库），3.0 把它从「用了几个基础控件」推到「整套设计体系」，并升到 0.9.5-rc06。

- **Miuix 控件**：新增 `InputField`（搜索）、`LinearProgressIndicator`（进度）、`Checkbox`（多选）、`ColorPicker`（取色）、`FloatingNavigationBar`（底栏）
- **Miuix 模块**：新增 `miuix-blur`（图层采样模糊）、`miuix-material`（边缘高光）、`miuix-glass`（玻璃管线）
- **动态主题**：`ThemeController` + `ColorSchemeMode`，运行时换模式、换种子色、重建整套配色
- **卡片式切页**：子页面以圆角卡片从右侧推入，下层左移并压暗，可从左边缘右滑返回，支持跟手拖动与速度判定
- **三 Tab 滑动**：签到 / 转换 / 设置可左右滑动，底部高亮胶囊随手指连续移动
- **液态玻璃底栏**：模糊 / 液态玻璃 / 悬浮胶囊三档，液态玻璃基于真实 `RenderEffect` + 透镜折射 shader
- **自定义主题色**：手动指定种子色生成调色板，用于绕过没有壁纸取色接口的国产 ROM
- **主题预览卡片**：浅色 / 深色用真实渲染的迷你手机预览，不再是下拉选项
- **状态卡片**：签到页顶部按状态色区分正常 / 暂停 / 未安装，带最近一次结果

---

## 已知问题

### 酷狗 KGG（v5）不支持

`.kgg` 依赖酷狗客户端本机的密钥库（`KGMusicV3.db`），需要在设备上用客户端完整播放过一次才能拿到密钥。
模块会明确提示「KGG（v5）需要酷狗客户端密钥库，暂不支持」，不会产出打不开的文件。

### KGM v3/v4 的实现说明

早期版本（2.3.1 及以前）用的是 music-decode 那套老算法，对 3.4.4 下载的文件无效。
2.4.0 起换成正确的密钥流算法，已经用两个真实文件验证：

| 文件 | 输出 | 校验 |
|---|---|---|
| 千本桜 `.kgm.flac` | 32,475,276 字节 FLAC，16 bit / 44.1 kHz / 4.2 分钟 | 与参考实现 SHA256 一致 |
| 本草纲目 `.kgm.flac` | 26,118,586 字节 FLAC，24 bit / 44.1 kHz / 3.5 分钟 | 与参考实现 SHA256 一致 |

算法要点：

```
@0x00   13 字节稳定魔数（第 14-16 字节各版本不同，只比对前 13 字节）
@0x10   u32 LE  音频偏移 = 1024
@0x14   u32 LE  加密版本 = 3 或 4（5 是 KGG，不支持）
@0x1C   16 字节每文件密钥，末位补 0 凑成 17 字节

每 16 字节一块，相位 = 块号 % 17，整块共用一个公钥字节 pub[块号]：
  plain = scramble(cipher ^ ownKey[(相位*16 + 列) % 17])
        ^ scramble(pub[块号] ^ MEND[(相位*16 + 列) % 272])
  scramble(x) = x ^ ((x & 0x0F) << 4)
```

需要两份数据：272 字节固定表 `MEND`，和 73 MiB 公钥流（打包成 92 KB 的 `kugou_key.xz`，首次使用时展开到应用私有目录）。
实现参考了 [music-geshizhuanhuan](https://github.com/HRuiCcc/music-geshizhuanhuan)（MIT）。

### 其他未实测项

- NCM / QMC 解密代码来自开源项目，逻辑未改，但没有真实样本验证
- 音质锁定的 hook 只做过静态契约校验，未真机验证效果
- KGM v4 的代码路径与 v3 相同，但没有 v4 样本可测

---

## 安装

1. 手机已安装并激活 LSPosed
2. 安装 APK
3. LSPosed → 模块 → 勾选「酷狗音乐概念版助手」
4. 作用域勾选「酷狗概念版」
5. 强制停止酷狗概念版后重新打开

所有版本包名和签名一致，可直接覆盖安装。

## 卸载还原

- **关单个功能**：界面里关掉对应开关，立即生效
- **全部还原**：LSPosed 停用模块，或卸载 APK
- 设置都存在模块自己身上，卸载即清，酷狗自身数据不受影响

---

## 构建

需要：JDK 21、Android SDK（build-tools 37.0.0、platform 37）、Gradle 9.6.0。

```powershell
cd app2
powershell -File .\build2.ps1
```

版本号只在 `app2/app/build.gradle.kts` 维护，构建脚本自动读取，产物按版本归档到 `releases/`，已存在的版本拒绝覆盖。

发版流程：

1. 改 `versionCode`（+1）和 `versionName`
2. 更新 `CHANGELOG.md`
3. 更新 `VERSIONS.md` 表格
4. 构建

---

## 项目结构

```
module/          纯 Java 的 Xposed 模块（无界面，可独立构建）
app2/            完整 APK：模块 + Compose 界面 + 音频处理
  app/src/main/java/.../autosign/
    MainHook.java          Xposed 入口
    AutoSignWorker.java    签到
    QualityLock.java       音质锁定
    HiResUnlock.java       Hi-Res 档位显示
    audio/                 音频探测、转换、解密
```

---

## 免责声明

本项目仅用于处理你自己有权访问的本地文件，以及你自己账号的客户端功能。

- 不破解会员权益，不伪造账号字段，不修改服务端数据
- 音质锁定只改本地判定，账号没有的权益服务端仍会拒绝
- 解密功能面向本地已下载文件，不提供任何内容获取渠道
- 使用本模块造成的账号风险由使用者自行承担

---

## 第三方组件

| 组件 | 许可 | 用途 |
|---|---|---|
| [music-decode](https://github.com/wzy1tenyears/music-decode) | MIT | NCM / KGM / QMC 解码流程 |
| [qmc-decoder](https://github.com/Preburger/qmc-decoder) | MIT | QMC 种子流算法 |
| [unlock-music](https://github.com/ix64/unlock-music) | BSD-3-Clause | KGM 头部与密钥变换 |
| XZ Embedded / XZ for Java | 0BSD | 解压 KGM 掩码 |
| FFmpegKit | LGPL-3.0 | 音频转码 |

详见 `app2/THIRD_PARTY_NOTICES.md`。

---

## 许可证

本项目使用 [PolyForm Noncommercial 1.0.0](LICENSE) —— **仅限非商业用途**。

- 可以：个人使用、学习研究、自己改、分享给别人（非商业）
- 不可以：任何商业用途（打包卖、公司内部商业项目、付费服务等）
- 分发时必须保留 LICENSE 里的 `Required Notice` 那行

> 如果你需要商业授权，可以开 issue 联系作者。

第三方组件遵循各自许可（MIT / BSD-3 / 0BSD / LGPL-3.0），详见 `app2/THIRD_PARTY_NOTICES.md`。
