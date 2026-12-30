# 酷狗概念助手

酷狗概念版（`com.kugou.android.lite` 3.4.4 / 10860）的 LSPosed 模块，同一个 APK 同时包含 Xposed 模块与独立管理界面。

当前版本 **3.3.1**。全版本签名一致，任意旧版可直接覆盖安装。安装包见 [Releases](https://github.com/dxjzjj668/kugou-concept-helper/releases)。

---

## 功能一览

- **自动签到**：打开酷狗概念版时自动领取每日概念 VIP。调用宿主原生接口，按账号 + 北京时间日期去重，不保存令牌、不改服务端数据。
- **Hi-Res 音质显示开关**：打开宿主内部被灰度隐藏的 Hi-Res 档位选项（仅控制显示，能否播放仍由服务端按账号权益决定）。**3.1.0 修复了它在后台 / 息屏后自己消失、必须回模块重拨开关才恢复的问题。**
- **关于与更新检查**：设置 → 关于里说明各功能作用、显示当前版本，可手动检查更新；自动检查默认开启、每天最多一次。
- **音质锁定 / 自动抬起**：固定本地音质上限（防止被改低后自动降档），并在播放前把低于目标档位的音质抬到目标档。3.3.x 现行机制：不再篡改返回值，改走宿主官方切档接口 `setUserSelQuality`（仍以服务端结果为准）。
- **本地加密音乐解密**：
  - 酷狗 `.kgm` / `.kgma` / `.vpr`（含伪装成 `.flac` 的）：**v3 已实测可用，v4 暂无样本**（2.4.0 起）
  - 网易云 `.ncm`：代码已接入，**未用真实歌曲样本验证**
  - QQ 音乐 `.qmc0` / `.qmc2` / `.qmc3` / `.qmcflac` / `.qmcogg`：代码已接入，**未用真实歌曲样本验证**
  - 酷狗 `.kgg`（v5）：**不支持**（依赖客户端本机密钥库）
- **格式转换与筛选管理**：
  - 通过 FFmpeg 输出 `MP3` / `M4A` / `FLAC` / `WAV`（保留标题、歌手、专辑、封面），也可选「保持原样（只解密不重编码）」
  - 支持搜索歌名、单首独立转换、勾选多选与全选（支持只全选筛选结果）、进度条与默认下载目录提示
- **Miuix 界面**：自 2.0.0 起采用 Miuix，3.0.0 重构为悬浮底栏（签到 / 转换 / 设置，支持模糊与液态玻璃效果）、卡片式切页与右滑返回、自定义主题色与深浅色预览卡片。

---

## 版本演进

完整改动见 [CHANGELOG.md](CHANGELOG.md)，全部构建登记见 [VERSIONS.md](VERSIONS.md)，实现原理与开发踩坑记录见 [docs/TECHNICAL.md](docs/TECHNICAL.md)。

| 版本 | 说明 |
| --- | --- |
| **3.3.1** | 修复 3.3.0 误把签到提示的「概念 VIP」写成「畅听 VIP」，5 处文案全部改回「概念 VIP」（签到逻辑没动） |
| **3.3.0** | 修复 Hi-Res 选项在后台/息屏后消失；新增「关于」页与检查更新；强制高音质改走宿主官方切档接口（不再出现「试听歌曲下载超时」）；全版本签名统一 |
| **3.0.0** | 界面重构、搜索筛选与单首转换、多选/全选筛选、流畅度优化、「保持原样」输出 |
| **2.4.0** | 修复酷狗 KGM v3/v4 解密算法，正式可用 |
| 2.3.1 | 修正酷狗文件头识别，解不开时明确报错（算法仍未修好） |
| 2.3.0 | 新增音质锁定与播放前自动抬升音质 |
| 2.2.0 | 接入 KGM / NCM / QMC 解密框架（酷狗 KGM 本版实际失败） |
| 2.1.0 | 新增 Hi-Res 选项显示开关、接入 FFmpeg 转码 |
| 2.0.0 | 首次加入 Miuix 界面，更名为「酷狗概念助手」，支持本地音频识别 |
| 1.0.0 | 初版纯 LSPosed 模块（无界面、无图标）：自动领取每日概念 VIP |

---

## 已知限制

- **酷狗 `.kgg`（v5）不支持**：依赖客户端本机密钥库 `KGMusicV3.db`，模块会直接提示不支持，不会产出废文件。
- **网易云 `.ncm` / QQ 音乐 `.qmc*` 未经真实文件验证**：沿用开源实现，不保证能解开真实下载文件。
- **音质切档的最终结果仍由服务端决定**：3.3.x 不再篡改返回值，改走宿主官方切档接口 `setUserSelQuality`（仍以服务端结果为准）。
- **仅适配酷狗概念版 3.4.4（10860）**。

---

## 安装与卸载

1. 手机已安装并激活 LSPosed
2. 安装 APK
3. LSPosed → 模块 → 勾选「酷狗概念助手」（1.0.0 名称为「酷狗概念版自动签到」）
4. 作用域勾选「酷狗概念版」
5. 强制停止酷狗概念版后重新打开

- **关闭单个功能**：在 App 内关闭对应开关即可。
- **完全还原**：在 LSPosed 停用模块，或直接卸载 APK。设置存在模块自身，酷狗自身数据不受影响。

---

## 构建

需要 JDK 21、Android SDK（build-tools 37.0.0、platform 37）、Gradle 9.6.0：

```powershell
cd app2
powershell -File .\build2.ps1
```

版本号只在 `app2/app/build.gradle.kts` 维护，产物自动归档到 `releases/`，已存在版本会拒绝覆盖。

---

## 项目结构

```text
module/          纯 Java 的 Xposed 模块（无界面，可独立构建）
app2/            完整 APK：模块 + Miuix 界面 + 音频解密与转码
  app/src/main/java/.../autosign/
    MainHook.java          Xposed 入口
    AutoSignWorker.java    自动签到
    QualityLock.java       音质锁定
    HiResUnlock.java       Hi-Res 档位显示
    audio/                 音频识别、解密、转换
```

---

## 免责声明

本项目仅用于处理你自己有权访问的本地文件，以及你自己账号的客户端功能。不破解会员权益，不伪造账号字段，不修改服务端数据，不提供任何内容获取渠道。使用本模块造成的账号风险由使用者自行承担。

---

## 第三方组件与致谢

| 组件 | 许可 | 用途 |
| --- | --- | --- |
| [music-geshizhuanhuan](https://github.com/HRuiCcc/music-geshizhuanhuan) | MIT | KGM v3/v4 解密算法参考 |
| [music-decode](https://github.com/wzy1tenyears/music-decode) | MIT | NCM / KGM / QMC 解码流程 |
| [qmc-decoder](https://github.com/Preburger/qmc-decoder) | MIT | QMC 种子流算法 |
| [unlock-music](https://github.com/ix64/unlock-music) | BSD-3-Clause | KGM 头部与密钥变换 / 密钥流数据 |
| XZ Embedded / XZ for Java | 0BSD | 解压解密密钥资源 |
| FFmpegKit | LGPL-3.0 | 音频转码 |
| [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix) | Apache-2.0 | Android Compose 界面组件库 |

详见 `app2/THIRD_PARTY_NOTICES.md`。

---

## 许可证

本项目使用 [PolyForm Noncommercial 1.0.0](LICENSE)（仅限非商业用途）。

- 允许：个人使用、学习研究、修改与非商业分享
- 禁止：任何商业用途（打包售卖、公司内部商业项目、付费服务等）
- 分发时须保留 LICENSE 中的 `Required Notice`
