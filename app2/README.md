# 酷狗概念助手 2.3.0

同一个 APK 同时包含 LSPosed 模块和独立 Miuix 界面，包名与 1.0.0 相同、签名证书相同，可覆盖安装。

## 功能

- 仅支持酷狗概念版 `com.kugou.android.lite` 3.4.4（10860）。
- 打开酷狗时调用宿主原生接口领取每日概念 VIP；按账号与北京时间日期去重。
- 界面可关闭/开启自动签到、排队一次手动签到、查看最近结果和宿主版本。
- 通过系统文件选择器扫描本地音频，不申请存储权限，不修改源文件。
- 识别 MP3、M4A、FLAC、WAV、OGG 等常见容器并修复扩展名；其他可被系统解码的音频可转码为 M4A（AAC 192 kbps）。
- 内置本地解密核心（移植自 music-decode）：NCM、KGM、KGMA、VPR、QMC0/QMC2/QMC3/QMCFLAC/QMCOGG 先还原成原始 MP3/FLAC/OGG，再按所选格式导出。
- 重复转换使用 `name (1).ext` 等新文件名，不覆盖旧结果。
- 输出格式可选 MP3 / M4A / FLAC / WAV，由 FFmpeg 实际转码并保留标签。
- Hi-Res 开关只打开 3.4.4 已有的显示门闸；音质仍由服务端按账号权益决定。

## 解密格式说明

| 来源 | 扩展名 | 说明 |
| --- | --- | --- |
| 网易云 | `.ncm` | AES + keybox，解密后按原容器写回 ID3 / Vorbis 标签与封面 |
| 酷狗 | `.kgm` `.kgma` `.vpr` | 需要内置 78 MiB 掩码表，首次使用会展开到应用私有目录 |
| QQ 音乐 | `.qmc0` `.qmc2` `.qmc3` `.qmcflac` `.qmcogg` | 纯种子流异或，无文件头 |

首次处理 KGM/VPR 时会多花几秒展开掩码（约 78 MiB 私有存储），之后复用。
`.kgg` 依赖酷狗客户端本机密钥库，本 APK **不** 支持，会显示为"未识别的加密容器"。

输出格式选"保持原样"时直接导出解密后的原始容器，不做二次压缩。

## 构建与验证

在本目录运行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build2.ps1
```

脚本使用项目内的 JDK 21、Gradle 9.6.0、Android SDK 37、AGP 9.4.1 和独立临时目录，不修改系统 Java、Android SDK 或环境变量。

构建流程：

1. 运行 `testDebugUnitTest`（签到策略和音频格式识别测试）。
2. 构建并使用 1.0.0 的原签名密钥签名 Release APK。
3. 运行 apksigner 验证。
4. 运行 `../module/verify_contract.py`，核对 3.4.4 原生签到接口、Xposed 入口和 compileOnly 边界。

输出：`dist/KGConceptAutoSign-2.3.0.apk`。

## 音质锁定 / 自动切换

宿主的音质决策链（3.4.4 实测反编译）：

```text
com.kugou.android.common.utils.e.c(Context)      决定本次播放用哪一档
  ├─ e.d()                                       用户在设置里选的档位
  └─ EnvManager.getMaxListenQuality()            账号音质上限（本地键 10001，按 uid 存）
  → 两者取小                                      ← 上限被低估时音质自己往下掉
```

档位数值（`com.kugou.common.entity.h`）：`0` 流畅、`1` 标准、`2` 高品、`3` 无损、`5` Hi-Res（宿主自己跳过了 4）。

模块提供两个独立开关：

- **锁定音质**：把 `getMaxListenQuality()` 固定成目标档位，取小逻辑不再生效，播放和下载都不会自动降档。
- **检测到低音质时自动抬起**：hook 上面那个决策方法，返回的档位低于目标时直接换成目标档，不用手动改。

两个开关都只改本地判定，不改登录态、不改服务端数据。账号确实没有某档权益时，服务端仍会拒绝该码率，宿主会自己回退，不会卡死。

## 数据与还原

- 自动签到设置和最近结果保存在模块自己的 `kg_concept_settings` SharedPreferences 中。
- 酷狗进程通过 ContentProvider `com.dxjzjj.kgconcept.autosign.settings` 读取开关和手动请求、回写结果。
- 每日签到记录仍位于酷狗私有存储的 `kg_concept_auto_sign` 中，不含 token；卸载模块不会自动删除。
- 转换输出目录的 SAF 授权保存在 `output_tree` 中；卸载模块后由系统清理。
- 在 LSPosed 停用并卸载 APK 即停止签到和界面功能；删除转换结果目录只删除输出，不影响原歌曲。
