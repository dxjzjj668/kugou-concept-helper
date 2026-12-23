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
## 3.0 是一次界面重构

功能面没有新增，但操作手感、性能和几个长期存在的 bug 一起处理了。

## 新的界面层

**卡片式切页**
子页面（主题设置 / 音质设置）以圆角卡片从右侧推入，下层页面左移 20% 并压暗 24%。
可从卡片左边缘 24% 宽度起手右滑返回，拖过 62% 或快速一甩即关闭。

卡片只圆左侧两角，半径随进度收到 0——铺满全屏还留圆角会在四角漏出下面那页。
下层用 `translationX` 左移而非缩放，左边缘保持贴屏，露出的是同一页被推走的一条。
拖动只读进度不重组，位移和圆角都在 `graphicsLayer` 里算。

**三个 Tab 可滑动**
签到 / 转换 / 设置改成 `HorizontalPager`，页面跟手，底部高亮胶囊随手指连续移动，不是松手才跳一下。

**液态玻璃底栏**
模糊 / 液态玻璃 / 悬浮胶囊三档。液态玻璃基于真实 `RenderEffect`、透镜折射 shader 和边缘高光，
不是叠个半透明色块。

**自定义主题色**
可手动指定种子色生成调色板。起因是部分国产 ROM（小米等）没有实现壁纸取色 provider，
Monet 只能退回系统默认色。

顺带修掉一个我们自己的 bug：`ThemeController(keyColor = Color.Unspecified)` 传的是「未指定」而非 `null`，
而 Miuix 只在 `keyColor == null` 时才去读系统调色板——所以壁纸取色在能取色的机器上也一直没真正生效。

## 本轮修掉的 7 个 bug

| 问题 | 根因 |
| --- | --- |
| 快速右滑收卡弹回 | 拖动增量取了负号，松手速度没取，符号不一致 |
| 底部导航栏每帧重组 | 滑动进度在组合阶段被读两次，滑一下整条栏重算几十次 |
| 换文件夹不刷新列表 | 缓存键只认文件数量，同数量的文件夹互相串 |
| 装完酷狗仍是红条 | 只在启动时检测一次，没有安装广播监听 |
| 组合期写状态 + 调系统接口 | pager 让相邻页常驻组合后暴露，每次启动/滑动一次 IPC |
| 页面垂直居中 | `HorizontalPager` 默认 `CenterVertically`，短页面浮在屏幕中间 |
| 底栏胶囊不跟随 | `Modifier.layout` 只读快照不订阅，改回 `offset { }` |

## 从 2.5.4 以来的功能累积

- **音频解密扩展**：从只有 KGM 扩展到 NCM / KGM / QMC 三大平台
- **格式转换**：MP3 / M4A / FLAC / WAV，FFmpeg 完成，保留标签
- **音质锁定与自动抬起**：治「音质自己往下掉」

## 已知限制

- `.kgg`（v5）仍不支持，需要酷狗客户端密钥库（`KGMusicV3.db`）
- NCM / QMC 解密代码来自开源实现，逻辑未改，但没有真实样本验证
- 音质锁定只改本地判定，账号没有对应权益时服务端仍会拒绝该码率，宿主会自动回退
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
