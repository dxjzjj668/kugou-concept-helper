"""Create the 2.4.0 release and upload the APK, using UTF-8 JSON.

Windows PowerShell 5.1 mangles non-ASCII in ConvertTo-Json, so this goes through
Python's json module which always emits valid UTF-8.
"""
import json
import os
import urllib.error
import urllib.request
from pathlib import Path

TOKEN = os.environ["GH_TOKEN"]
OWNER = "dxjzjj668"
REPO = "kugou-concept-helper"
TAG = "v2.4.0"
APK = Path(r"C:\Users\dxjzj\Documents\deepseek-harness\default-workspace"
           r"\KGConceptAutoSign\releases\KGConceptAutoSign-2.4.0.apk")

NAME = "v2.4.0 · 酷狗 KGM v3/v4 解密跑通"

BODY = """\
## 终于能解开酷狗 3.4.4 下载的加密文件了

2.3.1 及以前用的是 music-decode 的老算法，对 3.4.4 无效。根因是三个关键常量全错：

| 项目 | 旧实现（错） | 正确做法 |
| --- | --- | --- |
| 掩码 | 78 MB 的 `kgm.mask` | 272 字节固定表 `MEND` |
| 公钥 | 无 | 独立密钥流 `kugou_key.xz`（73 MiB，压缩后 92 KB） |
| 每文件密钥 | header[28:44]，16 字节 | header[0x1C:0x2C]，16 字节 + 补 0 凑 17 字节 |
| 算法 | 按字节流式异或 | 按 16 字节块、17 相位查表 |

## 实测验证

两个真实文件，与参考实现逐字节比对：

| 文件 | 输出 | 结果 |
| --- | --- | --- |
| 千本桜 `.kgm.flac` | 32,475,276 字节 FLAC，16 bit / 44.1 kHz / 4.2 分钟 | SHA256 一致 |
| 本草纲目 `.kgm.flac` | 26,118,586 字节 FLAC，24 bit / 44.1 kHz / 3.5 分钟 | SHA256 一致 |

## 顺带的改动

- 资源从 78 MB 换成 92 KB，**APK 体积从 51.4 MB 降到 50.9 MB**
- 除 `.kgg` 外，`.kgm` `.kgma` `.vpr` 以及伪装成 `.flac` 的都走同一套逻辑
- 新增 21 个单元测试，覆盖魔数匹配、块对齐、分块无关性、变换可逆性

## 还没有的

- `.kgg`（v5）仍不支持，需要客户端密钥库
- v4 路径与 v3 相同，但没有 v4 样本可测

## 实现来源

参考 [music-geshizhuanhuan](https://github.com/HRuiCcc/music-geshizhuanhuan)（MIT），密钥流为 unlock-music 的公开数据。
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


print("== 查找已有 release ==")
existing = None
try:
    existing = api("GET", f"https://api.github.com/repos/{OWNER}/{REPO}/releases/tags/{TAG}")
    print(f"   已存在: {existing['html_url']}")
except SystemExit:
    print("   不存在，创建")

if existing:
    release = api("PATCH", f"https://api.github.com/repos/{OWNER}/{REPO}/releases/{existing['id']}",
                  {"name": NAME, "body": BODY})
    print(f"   已更新: {release['html_url']}")
else:
    release = api("POST", f"https://api.github.com/repos/{OWNER}/{REPO}/releases", {
        "tag_name": TAG,
        "name": NAME,
        "body": BODY,
        "draft": False,
        "prerelease": False,
    })
    print(f"   已创建: {release['html_url']}")

attached = [a["name"] for a in release.get("assets", [])]
if APK.name in attached:
    print(f"== APK 已存在: {APK.name}")
else:
    print(f"== 上传 {APK.name} ({APK.stat().st_size / 1048576:.2f} MB)")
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
    print(f"   已上传: {asset['browser_download_url']}")
