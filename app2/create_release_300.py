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

NAME = "v3.0.0 · 界面重构"

BODY = """\
## 3.0 只改了两件事

界面，和七个 bug。功能面只加了一个输出选项，解密算法一行没动。

## 界面

### Miuix 用得更深了

Miuix **不是 3.0 才引入的**——2.0.0 起界面就是 Miuix（当时 0.9.0）。
3.0 把它从「用了几个基础控件」推到「整套设计体系」，并升到 0.9.5-rc06。

2.4.0 只用了 9 个控件：`Card`、`Text`、`Button`、`ButtonDefaults`、`Scaffold`、
`SmallTopAppBar`、`SwitchPreference`、`ArrowPreference`、`MiuixTheme`。

3.0 新增：

| 控件 | 用在哪 |
| --- | --- |
| `InputField` | 转换页搜索框 |
| `LinearProgressIndicator` | 转换进度条 |
| `Checkbox` | 文件多选 |
| `ColorPicker` + `ColorSpace` | 自定义主题色取色 |
| `FloatingNavigationBar` | 底部导航 |

还多了三个库：`miuix-blur`（图层采样模糊）、`miuix-material`（边缘高光）、
`miuix-glass`（玻璃管线）。液态玻璃不是画个半透明色块，而是用这套库对真实内容做
`RenderEffect` 采样 + 透镜折射。

主题控制也从静态（整个 `MiuixTheme` 包一层）升到动态（`ThemeController` + `ColorSchemeMode`），
才能运行时换模式、换种子色。

> 编译目标从 API 37 提到 37.2。只影响构建，minSdk 仍是 26。

### 导航从两个按钮变成真正的底栏

2.4.0 的「导航」其实是两个并排的 `Button`，点一下切换，连图标都没有。
3.0 换成 `FloatingNavigationBar`：自绘图标 + 文字、跟随主题色的高亮胶囊、
可悬浮成胶囊或占满横带、可叠模糊或液态玻璃。

### 卡片式切页

子页面以圆角卡片从右侧推入，下层左移 20% 并压暗 24%。
可从卡片左边缘 24% 宽度起手右滑返回，拖过 62% 或快速一甩即关闭。
三个主页面改成可左右滑动，底部高亮胶囊随手指连续移动。

- 卡片只圆**左侧两角**，半径随进度收到 0——铺满全屏还留圆角会在四角漏出下面那页
- 下层用 `translationX` 左移而非缩放——左边缘保持贴屏
- 拖动只读进度不重组，位移和圆角都在 `graphicsLayer` 里算
- 返回手势只认左侧起手——卡片里全是开关和取色器滑杆，它们本身就是横向拖动

### 液态玻璃底栏

模糊 / 液态玻璃 / 悬浮胶囊三档，基于真实 `RenderEffect` + 透镜折射 shader。
需要 Android 12 及以上。

### 其他外观改动

- **状态卡片重做**：签到页横幅从一行字变成带图标的整块卡片，状态色区分正常 / 暂停 / 未安装
- **主题设置页**：浅色 / 深色改成两张真实渲染的**预览卡片**，不再是下拉选项
- **自定义主题色**：手动指定种子色，绕过没有壁纸取色接口的国产 ROM
- **图标自绘**：三个 tab 图标用 `ImageVector` 手画 24×24 矢量
- **搜索框**：转换页原来没有搜索，3.0 加了 Miuix `InputField`
- **列表改 LazyColumn**：只渲染可见行，缓存 `DocumentFile.name`
- **转换进度**：`LinearProgressIndicator` 显示当前文件名和 x/y 计数
- **边到边**：去掉 Scaffold 默认内边距，内容延伸到状态栏和导航栏下方

## 功能

只加了一个输出选项：**「保持原样（只解密/改扩展名）」**，只解包不重新编码。

解密算法本身一行没动，还是 2.2.0 / 2.4.0 那套。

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

## 安装

1. 手机已安装并激活 LSPosed
2. 安装 APK
3. LSPosed → 模块 → 勾选「酷狗音乐概念版助手」
4. 作用域勾选「酷狗概念版」
5. 强制停止酷狗概念版后重新打开

所有版本包名和签名一致，可直接覆盖安装，无需卸载旧版。

## 其他功能见对应版本

自动签到（1.0.0）、模块与界面合一（2.0.0）、Hi-Res 与转码（2.1.0）、
本地解密（2.2.0）、音质锁定（2.3.0）、KGM v3 解密（2.4.0）——详见仓库的 CHANGELOG.md。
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
