"""Create the v3.0.0 release and upload the APK, using UTF-8 JSON.

Windows PowerShell 5.1 mangles non-ASCII in ConvertTo-Json, so this goes through
Python's json module which always emits valid UTF-8.

Usage:
    set GH_TOKEN=ghp_xxx
    python create_release_300.py

The token must have `repo` (classic) or Contents: Read and write (fine-grained).
It is read from the environment and never written to disk.
"""
import json
import os
import urllib.error
import urllib.request
from pathlib import Path

TOKEN = os.environ.get("GH_TOKEN")
if not TOKEN:
    raise SystemExit("GH_TOKEN is not set. Export a GitHub token first.")

OWNER = "dxjzjj668"
REPO = "kugou-concept-helper"
TAG = "v3.0.0"
APK = Path(r"C:\Users\dxjzj\Documents\deepseek-harness\default-workspace"
           r"\KGConceptAutoSign\releases\KGConceptAutoSign-3.0.0.apk")

NAME = "v3.0.0 · 卡片式切页与全新的界面层"

BODY = """\
## 3.0 把整个界面层重做了一遍

正式版只有两个：2.4.0 和 3.0.0。中间 2.5 – 2.9 是开发过程中连续迭代的构建，改动全部并入这一版。

## Miuix 用得更深了

Miuix **不是 3.0 才引入的**——2.0.0 起界面就是 Miuix（当时是 0.9.0）。
3.0 做的是把它从「用了几个基础控件」推到「整套设计体系」，并升到 0.9.5-rc06。

2.4.0 只用了 9 个控件：`Card`、`Text`、`Button`、`ButtonDefaults`、`Scaffold`、
`SmallTopAppBar`、`SwitchPreference`、`ArrowPreference`、`MiuixTheme`。

3.0 新增：

| 控件 | 用在哪 |
| --- | --- |
| `InputField` | 转换页搜索框 |
| `LinearProgressIndicator` | 转换进度条 |
| `Checkbox` | 文件多选 |
| `ColorPicker` + `ColorSpace` | 自定义主题色取色（OKLCH 三滑杆 + alpha） |
| `FloatingNavigationBar` | 底部导航 |

还多了三个库：

- `miuix-blur`：`layerBackdrop` / `drawBackdrop` 把页面内容存进图层，底栏实时采样做模糊
- `miuix-material`：`EdgeStroke` / `EdgeLightSource`，画液态玻璃的边缘高光
- `miuix-glass`：把前两个串起来的玻璃管线

液态玻璃不是自己画个半透明色块，而是用这套库对底下的真实内容做 `RenderEffect` 采样 + 透镜折射。

主题控制也从静态升到动态：2.4.0 只能整个 `MiuixTheme` 包一层，深浅色跟系统；
3.0 加了 `ThemeController` + `ColorSchemeMode` + 独立深浅色调色板，才能运行时换模式、换种子色。

> 编译目标从 API 37 提到 37.2。只影响构建，minSdk 仍是 26。

## 导航从两个按钮变成真正的底栏

2.4.0 的「导航」其实是两个并排的 `Button`，点一下切换，连图标都没有。
3.0 换成 `FloatingNavigationBar`：自绘图标 + 文字、跟随主题色的高亮胶囊、
可悬浮成胶囊或占满横带、可叠模糊或液态玻璃。

## 卡片式切页

子页面（主题设置 / 音质设置）以圆角卡片从右侧推入，下层页面左移 20% 并压暗 24%。
可从卡片左边缘 24% 宽度起手右滑返回，拖过 62% 或快速一甩即关闭。
三个主页面（签到 / 转换 / 设置）改成可左右滑动，底部高亮胶囊随手指连续移动。

几个刻意的选择：
- 卡片只圆**左侧两角**，半径随进度收到 0——铺满全屏还留圆角会在四角漏出下面那页
- 下层用 `translationX` 左移而非缩放——左边缘保持贴屏，露出的是同一页被推走的一条
- 拖动只读进度不重组，位移和圆角都在 `graphicsLayer` 里算，每帧只重绘一层
- 返回手势只认左侧起手——卡片里全是开关和取色器滑杆，它们本身就是横向拖动

## 液态玻璃底栏

模糊 / 液态玻璃 / 悬浮胶囊三档。液态玻璃基于真实 `RenderEffect`、透镜折射 shader 和边缘高光，
不是叠一个半透明色块。需要 Android 12 及以上。

## 外观进一步打磨

- **状态卡片重做**：签到页顶部横幅从一行字变成带图标的整块卡片，状态色区分正常 / 暂停 / 未安装，最近结果作为第三行
- **主题设置页**：浅色 / 深色改成两张真实渲染的**预览卡片**，按当前配色画出迷你手机的样子，选中描主题色边框
- **图标自绘**：三个 tab 图标用 `ImageVector` 手画 24×24 矢量，线条粗细和 Miuix 一致
- **搜索框**：转换页原来没有搜索，3.0 加了 Miuix `InputField`
- **列表改 LazyColumn**：只渲染可见行，同时缓存 `DocumentFile.name`，避免每帧走 ContentResolver
- **进度反馈**：`LinearProgressIndicator` 显示当前文件名和 x/y 计数
- **边到边**：去掉 Scaffold 默认内边距，内容延伸到状态栏和导航栏下方，模糊和玻璃效果才有内容可采样

## 自定义主题色

可手动指定种子色生成调色板。起因是部分国产 ROM（小米等）没有实现壁纸取色 provider，
系统根本给不出壁纸颜色。

顺带修掉一个我们自己的 bug：`ThemeController(keyColor = Color.Unspecified)` 传的是「未指定」而非 `null`，
而 Miuix 只在 `keyColor == null` 时才读系统调色板——所以壁纸取色在能取色的机器上也一直没真正生效。

## 功能

先说清楚：**解密算法的代码，3.0 一行没改。**

`KgmDecryptor` / `NcmDecryptor` / `QmcDecryptor` 三个文件最后一次改动分别是 2.4.0（KGM）和项目初始化（NCM、QMC）。
3.0 提交里 audio 目录只改了 `TargetFormat.kt` 一个文件，加了个「保持原样」的输出选项，12 行。

所以下面这条是 2.x 就有的能力：

**音频解密**（算法来自 2.2.0 / 2.4.0，3.0 未改动）

| 来源 | 格式 | 状态 |
| --- | --- | --- |
| 酷狗 | `.kgm` `.kgma` `.vpr`（含伪装成 `.flac` 的） | 已实测可用（2.4.0 算法） |
| 网易云 | `.ncm` | 已实现，**未用真实样本实测** |
| QQ 音乐 | `.qmc0` `.qmc2` `.qmc3` `.qmcflac` `.qmcogg` | 已实现，**未用真实样本实测** |
| 酷狗 | `.kgg`（v5） | 不支持，需要客户端密钥库 |

> NCM 和 QMC 从项目建立起就是原样移植的开源代码，一直没验证过真实样本，也没在 2.4.0 之后改动过。

**输出格式多了一个「保持原样」**
3.0 在 MP3 / M4A / FLAC / WAV 之外加了「保持原样（只解密/改扩展名）」，只解包、不重新编码。
这是 3.0 对转换功能唯一的实质改动。

**音频格式转换**（2.1.0 起）
MP3（320kbps）/ M4A（AAC 256kbps）/ FLAC / WAV，FFmpeg 完成，保留标签。
冷门格式（APE、WMA、AIFF 等）自动转码。重复转换不覆盖旧文件，自动加 `(1) (2)` 后缀。

**音质锁定与自动抬起**（2.3.0 起）
酷狗选音质时拿「你选的档位」和「它认为账号能听的上限」取小值，上限存在本地（键 10001，按账号存），
会被服务器回包改写成低值。
锁定把上限固定成你选的档位；自动抬起在播放前把低档位抬到目标档。

> 两个开关都只改本地判定。账号没有对应权益时服务端仍会拒绝那个码率，宿主会自己回退，不会卡死。

## 修掉的 7 个 bug

| 问题 | 根因 |
| --- | --- |
| 快速右滑收卡会弹回 | 拖动增量取了负号，松手速度没取，符号不一致 |
| 底部导航栏每帧重组 | 滑动进度在组合阶段被读两次，滑一下整条栏重算几十次 |
| 换文件夹不刷新列表 | 缓存键只认文件数量，同数量的文件夹互相串 |
| 装完酷狗仍是红条 | 宿主检测只在启动时算一次，没有安装广播监听 |
| 组合期写状态 + 调系统接口 | pager 让相邻页常驻组合后暴露，每次启动/滑动一次 IPC |
| 页面垂直居中（半屏空白） | `HorizontalPager` 默认 `CenterVertically` |
| 底栏胶囊不跟随 | 手写的 `Modifier.layout` 只读快照不订阅，改回 `offset { }` |

## 已知限制

- `.kgg`（v5）仍不支持，需要酷狗客户端密钥库（`KGMusicV3.db`）
- NCM / QMC 解密代码来自开源实现，逻辑未改，但没有真实样本验证
- 音质锁定只改本地判定，账号无对应权益时服务端仍拒绝，宿主自动回退
- 仅适配酷狗概念版 3.4.4（10860）

## 安装

1. 手机已安装并激活 LSPosed
2. 安装 APK
3. LSPosed → 模块 → 勾选「酷狗音乐概念版助手」
4. 作用域勾选「酷狗概念版」
5. 强制停止酷狗概念版后重新打开

所有版本包名和签名一致，可直接覆盖安装，无需卸载旧版。
"""


def api(method, url, payload=None):
    data = None
    headers = {
        "Authorization": f"token {TOKEN}",
        "Accept": "application/vnd.github+json",
        "User-Agent": "kgcp-releaser",
        "X-GitHub-Api-Version": "2022-11-28",
    }
    if payload is not None:
        data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        headers["Content-Type"] = "application/json; charset=utf-8"
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=120) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        detail = exc.read().decode("utf-8", "replace")
        raise SystemExit(f"{method} {url} -> {exc.code}\n{detail}")


if not APK.exists():
    raise SystemExit(f"APK not found: {APK}")

print(f"== checking release {TAG} ==")
existing = None
try:
    existing = api("GET", f"https://api.github.com/repos/{OWNER}/{REPO}/releases/tags/{TAG}")
    print(f"   exists: {existing['html_url']}")
except SystemExit:
    print("   not found, will create")

if existing:
    release = api("PATCH",
                  f"https://api.github.com/repos/{OWNER}/{REPO}/releases/{existing['id']}",
                  {"name": NAME, "body": BODY})
    print(f"   updated: {release['html_url']}")
else:
    release = api("POST", f"https://api.github.com/repos/{OWNER}/{REPO}/releases", {
        "tag_name": TAG,
        "name": NAME,
        "body": BODY,
        "draft": False,
        "prerelease": False,
    })
    print(f"   created: {release['html_url']}")

attached = [a["name"] for a in release.get("assets", [])]
if APK.name in attached:
    print(f"== asset already present: {APK.name}")
else:
    print(f"== uploading {APK.name} ({APK.stat().st_size / 1048576:.2f} MB)")
    upload_url = (f"https://uploads.github.com/repos/{OWNER}/{REPO}"
                  f"/releases/{release['id']}/assets?name={APK.name}")
    headers = {
        "Authorization": f"token {TOKEN}",
        "Accept": "application/vnd.github+json",
        "User-Agent": "kgcp-releaser",
        "Content-Type": "application/vnd.android.package-archive",
    }
    req = urllib.request.Request(upload_url, data=APK.read_bytes(),
                                 headers=headers, method="POST")
    with urllib.request.urlopen(req, timeout=900) as resp:
        asset = json.loads(resp.read().decode("utf-8"))
    print(f"   uploaded: {asset['browser_download_url']}")

print("== done ==")
