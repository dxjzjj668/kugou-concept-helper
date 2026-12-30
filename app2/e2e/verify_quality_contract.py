"""Verify the exact host symbols the quality hooks target.

Kept as a separate, narrower check from verify_contract.py so a quality-hook
regression names itself instead of hiding behind the sign contract.

Uses the Android SDK's apkanalyzer (ships with cmdline-tools), so it needs no
DEX parser from outside this repository.

3.3.0 target set
----------------
The module no longer rewrites getMaxListenQuality() or the picker's result: that
changed only the numbers the app reads and skipped the IPC that actually tells the
playback service to fetch a different stream, which is what produced the "试听歌曲
下载超时" failures. Now the host decides, and the module reports the decision back
through the host's own official switch:

  * e.c(Context)                              — read what the host decided
  * PlaybackServiceUtil.setUserSelQuality(String,int,boolean)
                                              — the switch that does the IPC
  * musicfees.a.b.a()Z                        — the Hi-Res display gate
  * com.kugou.common.entity.h                 — the tier enum
"""
import argparse
import os
import subprocess


# Each expected method is the "name(args)" tail, matching apkanalyzer's
# "<owner> <returnType> name(args)" rows.
QUALITY_EXPECTED = {
    # The quality picker the module observes (result is read, never rewritten).
    "com.kugou.android.common.utils.e": {"c(android.content.Context)"},
    # The official tier switch: this is the call that tells the playback service.
    "com.kugou.framework.service.util.PlaybackServiceUtil": {
        "setUserSelQuality(java.lang.String,int,boolean)",
    },
    # com.kugou.common.entity.h — the tier enum, read for its numeric values.
    "com.kugou.common.entity.h": {"a()", "a(int)"},
    # The Hi-Res gate that decides whether the tier is offered at all.
    "com.kugou.framework.musicfees.a.b": {"a()"},
}


def find_apkanalyzer(explicit):
    if explicit:
        return explicit
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if sdk:
        candidate = os.path.join(sdk, "cmdline-tools", "latest", "bin",
                                 "apkanalyzer.bat" if os.name == "nt" else "apkanalyzer")
        if os.path.exists(candidate):
            return candidate
    raise SystemExit("apkanalyzer not found; pass --apkanalyzer or set ANDROID_HOME")


def read_members(apkanalyzer, apk):
    completed = subprocess.run(
        [apkanalyzer, "dex", "packages", "--defined-only", apk],
        capture_output=True, text=True, encoding="utf-8", errors="replace")
    text = completed.stdout + completed.stderr
    result = {}
    current = None
    for line in text.splitlines():
        if line.startswith("C "):
            parts = line.split("\t")
            if len(parts) >= 4:
                current = parts[3].strip()
                result.setdefault(current, set())
        elif line.startswith("M ") and current:
            parts = line.split("\t")
            if len(parts) >= 4:
                result[current].add(parts[3].strip())
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", help="Kugou Concept 3.4.4 APK")
    parser.add_argument("--apkanalyzer", default=None)
    args = parser.parse_args()

    members = read_members(find_apkanalyzer(args.apkanalyzer), args.apk)
    if not members:
        raise SystemExit("Could not read the host class list")

    missing = []
    for owner, signatures in QUALITY_EXPECTED.items():
        have = members.get(owner)
        if have is None:
            missing.append("class %s not found" % owner)
            continue
        for signature in sorted(signatures):
            if not any(row.endswith(" " + signature) or row == signature for row in have):
                missing.append("%s -> %s not found" % (owner, signature))

    if missing:
        raise SystemExit("Missing host definitions for quality hooks:\n  " +
                         "\n  ".join(missing))
    print("Quality hooks: picker, official quality switch, tier enum and Hi-Res gate verified")


if __name__ == "__main__":
    main()
