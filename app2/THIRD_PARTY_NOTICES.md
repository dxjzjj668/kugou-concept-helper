# 第三方声明

本 APK 除了酷狗概念版签到模块外，还包含从
[music-decode](https://github.com/wzy1tenyears/music-decode) 移植的本地音频解密实现。
以下组件的许可要求随二进制一起保留本声明。

## music-decode

- 项目：https://github.com/wzy1tenyears/music-decode
- 许可：MIT
- 使用范围：NCM / KGM / VPR / QMC 解码流程、掩码与头部常量、元数据与封面写回逻辑

## qmc-decoder

- 项目：https://github.com/Preburger/qmc-decoder
- 许可：MIT
- 版权：2019 Preburger
- 使用范围：QMC 种子流算法（`QmcDecryptor` 内的 `Seed`）

## unlock-music KGM 实现

- 项目：https://github.com/ix64/unlock-music
- 许可：BSD 3-Clause
- 版权：ix64
- 使用范围：KGM / VPR 文件头识别、密钥与掩码变换（`KgmDecryptor`）

## XZ Embedded

- 项目：https://github.com/tukaani-project/xz-embedded
- 许可：0BSD
- 使用范围：运行时解压内置的 `assets/kgm.mask`

## XZ for Java

- 项目：https://tukaani.org/xz/java.html
- 许可：0BSD
- 使用范围：`app/libs/xz-1.10.jar`，解压 `assets/kgm.mask` 到应用私有目录

## FFmpegKit

- 项目：https://github.com/arthenica/ffmpeg-kit
- 许可：LGPL 3.0（audio 变体）
- 使用范围：普通音频转码

---

`assets/kgm.mask` 是从 music-decode 原样取得的 xz 压缩掩码表，未做修改。
它的用途仅是还原你自己已经下载到本机的歌曲文件，本 APK 不联网获取任何音频内容。
