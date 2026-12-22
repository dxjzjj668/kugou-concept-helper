"""Verify that each release APK actually contains what its version promises.

A cheap but decisive check: the versionName string embedded in the binary
manifest, plus the presence of markers that only exist from a given version on.
This stops a mislabelled file from being published.
"""
import re
import sys
import zipfile
from pathlib import Path

# Markers introduced by each version, as class names present in the dex.
MARKERS = {
    '2.3.1': ['UnsupportedVariant'],
    '2.3.0': ['QualityLock'],
    '2.2.0': ['NcmDecryptor', 'KgmDecryptor'],
}

def main():
    root = Path(sys.argv[1])
    rows = []
    for apk in sorted(root.glob('KGConceptAutoSign-*.apk')):
        version = apk.stem.split('-')[-1]
        with zipfile.ZipFile(apk) as z:
            dex = b''.join(z.read(n) for n in z.namelist()
                           if re.fullmatch(r'classes\d*\.dex', n))
            manifest = z.read('AndroidManifest.xml').decode('utf-16-le', 'ignore')

        embedded = version in manifest
        markers = MARKERS.get(version, [])
        found = {m: (m.encode('ascii') in dex) for m in markers}

        # 2.3.0 must NOT carry the 2.3.1 marker, and vice versa.
        inverse_ok = True
        if version == '2.3.0' and b'UnsupportedVariant' in dex:
            inverse_ok = False
        if version == '2.3.1' and b'QualityLock' not in dex:
            inverse_ok = False

        status = 'OK' if embedded and all(found.values()) and inverse_ok else 'PROBLEM'
        rows.append((version, apk.stat().st_size, embedded, found, inverse_ok, status))

    for version, size, embedded, found, inverse_ok, status in rows:
        print(f"{version}  {size/1048576:6.2f} MB  embedded={embedded}  "
              f"markers={found}  distinct={inverse_ok}  [{status}]")

    bad = [r for r in rows if r[5] != 'OK']
    print()
    print(f"{len(rows)} apk checked, {len(bad)} problem(s)")
    return 1 if bad else 0


if __name__ == '__main__':
    raise SystemExit(main())
