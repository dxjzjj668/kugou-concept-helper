"""Verify the exact host symbols the quality hooks target.

Confirms every class/method the module hooks actually exists in the host APK,
so a wrong name fails here instead of silently doing nothing on the phone.
"""
import re
import sys
import zipfile
from pathlib import Path

import importlib.util

PARSER = Path(__file__).resolve().parents[2] / "refs" / "KugouAutoSignin-source" / "scripts" / "check_apk_contract.py"
spec = importlib.util.spec_from_file_location("contract", PARSER)
contract = importlib.util.module_from_spec(spec)
spec.loader.exec_module(contract)

# What QualityLock hooks, and what it calls on the returned objects.
QUALITY_EXPECTED = {
    # EnvManager.getMaxListenQuality()Ljava/lang/String;  — LOCK target
    "Lcom/kugou/android/app/process/EnvManager;": {"getMaxListenQuality()Ljava/lang/String;"},
    # utils.e.c(Context)Lcom/kugou/common/entity/h;  — AUTO target
    "Lcom/kugou/android/common/utils/e;": {"c(Landroid/content/Context;)Lcom/kugou/common/entity/h;"},
    # com.kugou.common.entity.h — the tier enum
    "Lcom/kugou/common/entity/h;": {
        "a()I",                                    # read tier value
        "a(I)Lcom/kugou/common/entity/h;",         # value -> instance
    },
}


def main():
    host = sys.argv[1]
    found = contract.scan(host, set(QUALITY_EXPECTED))
    missing = []
    for owner, methods in QUALITY_EXPECTED.items():
        have = found.get(owner, set())
        for method in sorted(methods):
            if method not in have:
                missing.append(owner + " -> " + method)
    if missing:
        raise SystemExit("Missing host definitions for quality hooks:\n" + "\n".join(missing))
    print("Quality hooks: EnvManager, quality picker and enum methods all verified")


if __name__ == "__main__":
    main()
