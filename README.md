# 酷狗音乐概念版助手

> ⚠️ **解密功能对酷狗 3.4.4 的加密文件无效。**
> 酷狗新版用了未公开的 KGM v3 格式，目前解不开（自动签到、音质锁定、格式转换不受影响）。
> 详见下方[已知问题](#已知问题)。

酷狗概念版（`com.kugou.android.lite` 3.4.4 / 10860）的 LSPosed 模块。

同一个 APK 里同时包含 **Xposed 模块** 和 **独立界面**：模块负责在酷狗进程内自动签到和音质控制，界面负责设置和本地音频处理。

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
| 酷狗（老格式） | `.kgm` `.kgma` `.vpr` | 已实现，未实测 |
| 酷狗（v3 新格式） | 3.4.4 下载的加密文件 | **解不开**，见下方 |

解密后自动还原标题、歌手、专辑、封面，并按「歌名 - 歌手」命名。

### 格式转换
MP3 / M4A / FLAC / WAV 四种输出，由 FFmpeg 完成，保留标签。冷门格式（APE、WMA、AIFF 等）自动转码。

---

## 已知问题

### 酷狗 KGM v3 解不开

酷狗概念版 3.4.4 下载的加密文件使用未公开的新格式：

```
@0      13 字节魔数（老版前 13 字节相同，第 14-16 字节不同）
@16     u32 LE  头部长度 = 1024
@20     u32 LE  格式版本 = 3
@24     u32 LE  标志 = 1
@28     32 字节密钥材料（每文件不同）
@1024   加密音频（长度非 16 倍数，说明是流式变换）
```

已尝试并排除：music-decode 的 KGM 算法、32/16 字节密钥切片、mask 不同索引方式、nibble fold 两个方向、AES-128/256 的 CTR/CBC/ECB、ChaCha20、SM4-CTR、所有可能的数据起点、已知明文反推密钥表。

**结论**：开源实现（music-decode、unlock-music）都是针对老格式的，对新版无效。模块遇到这类文件会明确提示「这个版本的酷狗加密格式暂不支持」，不会产出打不开的文件。

**规避**：同一账号下存在未加密的 FLAC 文件，调整下载音质档位可以拿到明文。

### 其他未实测项

- NCM / QMC 解密代码来自开源项目，逻辑未改，但没有真实样本验证
- 音质锁定的 hook 只做过静态契约校验，未真机验证效果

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
