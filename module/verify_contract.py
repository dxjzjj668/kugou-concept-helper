"""Verify the exact 3.4.4 host contract and the packaged LSPosed entry."""
import argparse
import importlib.util
import re
import zipfile
from pathlib import Path

PARSER = Path(__file__).resolve().parents[1] / "refs" / "KugouAutoSignin-source" / "scripts" / "check_apk_contract.py"
spec = importlib.util.spec_from_file_location("contract", PARSER)
contract = importlib.util.module_from_spec(spec)
spec.loader.exec_module(contract)

EXPECTED = {
    "Lcom/kugou/common/environment/a;": {"bz()J"},
    "Lcom/kugou/android/app/businessactivity/a/b;": {"<init>()V", "a()Lrx/e;"},
    "Lcom/kugou/android/app/home/channel/entity/i;": {
        "a()Z", "c()I", "d()Ljava/lang/String;"
    },
    "Lrx/e;": {"a(Lrx/b/b;Lrx/b/b;Lrx/b/a;)Lrx/l;"},
    "Lrx/b/a;": {"a()V"},
    "Lrx/b/b;": {"call(Ljava/lang/Object;)V"},
    "Lrx/l;": {"unsubscribe()V"},
}

# Hi-Res gating flag and the tier enum the module relies on.
HIRES_EXPECTED = {
    "Lcom/kugou/framework/musicfees/a/b;": {"a()Z"},
    "Lcom/kugou/common/entity/h;": {"a()I"},
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", required=True)
    parser.add_argument("--module", required=True)
    args = parser.parse_args()

    host = contract.scan(args.host, set(EXPECTED) | set(HIRES_EXPECTED))
    missing = []
    for owner, methods in EXPECTED.items():
        missing.extend(owner + " -> " + method for method in sorted(methods - host.get(owner, set())))
    if missing:
        raise SystemExit("Missing host definitions:\n" + "\n".join(missing))

    hires_missing = []
    for owner, methods in HIRES_EXPECTED.items():
        hires_missing.extend(
            owner + " -> " + method for method in sorted(methods - host.get(owner, set())))
    if hires_missing:
        raise SystemExit("Missing Hi-Res definitions:\n" + "\n".join(hires_missing))

    endpoint = b"https://gateway.kugou.com/youth/v1/recharge/receive_vip_listen_song"
    with zipfile.ZipFile(args.host) as apk:
        assert any(endpoint in apk.read(name) for name in apk.namelist()
                   if re.fullmatch(r"classes\d*\.dex", name)), "Native reward URL not found"

    with zipfile.ZipFile(args.module) as apk:
        entry = apk.read("assets/xposed_init").decode("utf-8").strip()
        assert entry == "com.dxjzjj.kgconcept.autosign.MainHook", entry
        assert "AndroidManifest.xml" in apk.namelist()
        assert "classes.dex" in apk.namelist()
        assert not any(name.startswith("de/robv/android/xposed/") for name in apk.namelist())

    module = contract.scan(args.module, None)
    assert "Lcom/dxjzjj/kgconcept/autosign/MainHook;" in module
    assert "Lcom/dxjzjj/kgconcept/autosign/AutoSignWorker;" in module
    assert "Lcom/dxjzjj/kgconcept/autosign/SignPolicy;" in module
    assert "Lcom/dxjzjj/kgconcept/autosign/HiResUnlock;" in module
    assert not any(owner.startswith("Lde/robv/android/xposed/") for owner in module)
    print("Host contract: all native methods and reward URL verified")
    print("Hi-Res contract: display flag and quality enum verified")
    print("Module packaging: entry, implementation and compileOnly Xposed API verified")


if __name__ == "__main__":
    main()
