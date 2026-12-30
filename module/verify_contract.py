"""Verify the 3.4.4 host contract and the packaged LSPosed entry.

Replaces the old DEX-parser based check (refs/check_apk_contract.py, which lived
outside the repository). It uses the Android SDK's apkanalyzer, which ships with
cmdline-tools, so nothing outside this repo is required.

Checks:
  * every host class/method the module hooks or calls still exists in 3.4.4;
  * the native reward endpoint is still present in the host DEX;
  * the module APK carries the LSPosed metadata, the right entry point, and does
    NOT bundle the Xposed API (it is compileOnly).
"""
import argparse
import os
import re
import subprocess
import zipfile

# ---- what the module needs from the host -----------------------------------

# Signatures are the "name(args)" tail as apkanalyzer prints them, i.e. with no
# return type: one row looks like "<owner> <returnType> name(args)".

# Auto sign: native daily-listening reward protocol.
SIGN_EXPECTED = {
    "com.kugou.common.environment.a": {"bz()"},
    "com.kugou.android.app.businessactivity.a.b": {"<init>()", "a()"},
    "rx.e": set(),
}

# Hi-Res gate: the grey-release flag whose answer decides whether the tier shows.
HIRES_EXPECTED = {
    "com.kugou.framework.musicfees.a.b": {"a()"},
    "com.kugou.common.entity.h": {"a()"},
}

# Quality lock / auto raise.
QUALITY_EXPECTED = {
    # The picker the module observes. Its result is read, never rewritten: doing
    # that skipped the IPC that actually switches the stream, which is what broke
    # playback in 3.2.x.
    "com.kugou.android.common.utils.e": {"c(android.content.Context)"},
    # The official tier switch — the call that tells the playback service.
    "com.kugou.framework.service.util.PlaybackServiceUtil": {
        "setUserSelQuality(java.lang.String,int,boolean)",
    },
}

REWARD_URL = b"https://gateway.kugou.com/youth/v1/recharge/receive_vip_listen_song"

MODULE_ENTRY = "com.dxjzjj.kgconcept.autosign.MainHook"

MODULE_CLASSES = [
    "com.dxjzjj.kgconcept.autosign.MainHook",
    "com.dxjzjj.kgconcept.autosign.AutoSignWorker",
    "com.dxjzjj.kgconcept.autosign.SignPolicy",
    "com.dxjzjj.kgconcept.autosign.HiResUnlock",
    "com.dxjzjj.kgconcept.autosign.QualityLock",
    "com.dxjzjj.kgconcept.autosign.SettingsStore",
    "com.dxjzjj.kgconcept.autosign.VersionCompare",
]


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


def run(apkanalyzer, *args):
    completed = subprocess.run([apkanalyzer, *args], capture_output=True, text=True,
                               encoding="utf-8", errors="replace")
    return completed.stdout + completed.stderr


def host_classes(apkanalyzer, host):
    """Map of class -> raw member lines, from `dex packages --defined-only`."""
    text = run(apkanalyzer, "dex", "packages", "--defined-only", host)
    result = {}
    current = None
    for line in text.splitlines():
        # Class rows look like: "C d 7\t7\t810\tcom.kugou.framework.musicfees.a.b"
        if line.startswith("C "):
            parts = line.split("\t")
            if len(parts) >= 4:
                current = parts[3].strip()
                result.setdefault(current, set())
        elif line.startswith("M ") and current:
            parts = line.split("\t")
            if len(parts) >= 4:
                # "<owner> <returnType> <name>(<args>)"
                result[current].add(parts[3].strip())
    return result


def check_module_classes(members, expected, label, missing):
    for owner, signatures in expected.items():
        have = members.get(owner)
        if have is None:
            missing.append("%s: class %s not found" % (label, owner))
            continue
        for signature in signatures:
            # Rows are "<owner> <return> name(args)"; match the tail only, so a
            # change of return type does not hide a renamed or removed method.
            matched = any(row.endswith(" " + signature) or row == signature
                          for row in have)
            if not matched:
                missing.append("%s: %s -> %s not found" % (label, owner, signature))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", required=True, help="Kugou Concept 3.4.4 APK")
    parser.add_argument("--module", required=True, help="built module APK")
    parser.add_argument("--apkanalyzer", default=None)
    args = parser.parse_args()

    apkanalyzer = find_apkanalyzer(args.apkanalyzer)
    members = host_classes(apkanalyzer, args.host)
    if not members:
        raise SystemExit("Could not read host class list")

    missing = []
    check_module_classes(members, SIGN_EXPECTED, "sign", missing)
    check_module_classes(members, HIRES_EXPECTED, "hires", missing)
    check_module_classes(members, QUALITY_EXPECTED, "quality", missing)

    with zipfile.ZipFile(args.host) as apk:
        dex_names = [n for n in apk.namelist() if re.fullmatch(r"classes\d*\.dex", n)]
        found_url = any(REWARD_URL in apk.read(name) for name in dex_names)
    if not found_url:
        missing.append("host: native reward URL not found")

    with zipfile.ZipFile(args.module) as apk:
        names = apk.namelist()
        if "assets/xposed_init" not in names:
            missing.append("module: assets/xposed_init missing")
        else:
            entry = apk.read("assets/xposed_init").decode("utf-8").strip()
            if entry != MODULE_ENTRY:
                missing.append("module: xposed_init points at %r" % entry)
        if "AndroidManifest.xml" not in names:
            missing.append("module: AndroidManifest.xml missing")
        if not any(n.startswith("classes") and n.endswith(".dex") for n in names):
            missing.append("module: no classes.dex")
        if any(n.startswith("de/robv/android/xposed/") for n in names):
            missing.append("module: bundles the Xposed API (must be compileOnly)")

    module_members = host_classes(apkanalyzer, args.module)
    for wanted in MODULE_CLASSES:
        if wanted not in module_members:
            missing.append("module: class %s missing" % wanted)
    for name in module_members:
        if name.startswith("de.robv.android.xposed"):
            missing.append("module: bundles %s (must be compileOnly)" % name)
            break

    if missing:
        raise SystemExit("Contract verification failed:\n  " + "\n  ".join(missing))

    print("Host contract: sign protocol, reward URL and Hi-Res gate verified")
    print("Quality contract: picker and official quality switch verified")
    print("Module packaging: entry, implementation and compileOnly Xposed API verified")


if __name__ == "__main__":
    main()
