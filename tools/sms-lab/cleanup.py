"""Delete the exported SMS and the masked report from the private folder.

Only the two files these tools create are deleted. They are removed permanently
(not moved to the Recycle Bin).

Usage:
    python tools/sms-lab/cleanup.py
    python tools/sms-lab/cleanup.py --out-dir <private folder>
"""

import argparse
from pathlib import Path

FILES = ["sms-raw.tsv", "sms-report.md"]


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--out-dir", default=str(Path.home() / "parsely-private"))
    args = ap.parse_args()
    d = Path(args.out_dir).expanduser()

    for name in FILES:
        f = d / name
        if f.exists():
            f.unlink()
            print(f"deleted {f}")
    if d.is_dir() and not any(d.iterdir()):
        d.rmdir()
        print(f"removed empty folder {d}")

    print()
    print("On the phone: Settings > Developer options > Revoke USB debugging authorizations,")
    print("then turn off USB debugging.")


if __name__ == "__main__":
    main()
