"""Copy bank SMS from a USB-connected phone to a private folder on this PC.

Privacy rules this script follows:
- Messages are written only to the private folder (default: ~/parsely-private),
  which must be outside the repository.
- Messages from phone numbers (personal conversations) are dropped before
  anything is written. Only sender IDs with letters, like "AD-HDFCBK", are kept.
- The console only ever shows counts, never message text or senders.

Usage:
    python tools/sms-lab/export_sms.py
    python tools/sms-lab/export_sms.py --adb C:/path/to/adb.exe
    python tools/sms-lab/export_sms.py --from-file dump.txt   # parse a saved dump instead of the phone
"""

import argparse
import glob
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_OUT = Path.home() / "parsely-private"
RAW_NAME = "sms-raw.tsv"

PHONE_RX = re.compile(r"^\+?[0-9][0-9 ()\-]{5,}$")
ROW_SPLIT_RX = re.compile(r"(?m)^Row: \d+ ")
ROW_RX = re.compile(r"\A_id=(\d+), address=(.*?), date=(\d+), body=(.*)\Z", re.S)


def fail(msg: str) -> None:
    print(f"error: {msg}", file=sys.stderr)
    sys.exit(1)


def find_adb(explicit: str | None) -> str:
    if explicit:
        return explicit
    on_path = shutil.which("adb")
    if on_path:
        return on_path
    candidates = [
        os.path.expandvars(r"%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"),
        *glob.glob(os.path.expandvars(
            r"%LOCALAPPDATA%\Microsoft\WinGet\Packages\Google.PlatformTools*\platform-tools\adb.exe")),
    ]
    for c in candidates:
        if os.path.isfile(c):
            return c
    fail("adb not found. Install Android platform-tools or pass --adb <path to adb.exe>.")
    return ""


def adb(adb_path: str, *args: str) -> tuple[bytes, str]:
    """Returns (stdout bytes, stderr text)."""
    res = subprocess.run([adb_path, *args], capture_output=True, timeout=300)
    err = res.stderr.decode("utf-8", "replace")
    if res.returncode != 0:
        # stderr from adb is about the device, not message content
        fail(f"adb {args[0]} failed (exit {res.returncode}): {err.strip()[:200]}")
    return res.stdout, err


def check_device(adb_path: str) -> None:
    out = adb(adb_path, "devices")[0].decode("utf-8", "replace")
    states = [line.split("\t")[1] for line in out.splitlines()[1:] if "\t" in line]
    if not states:
        fail("no phone found. Connect it by USB and turn on USB debugging.")
    if "unauthorized" in states:
        fail("phone is connected but not authorized. Unlock it and accept the 'Allow USB debugging' prompt.")
    if states.count("device") != 1:
        fail(f"expected exactly one ready phone, found states: {states}")


def query_inbox(adb_path: str) -> str:
    raw, err = adb(adb_path, "exec-out", "content", "query",
                   "--uri", "content://sms/inbox",
                   "--projection", "_id:address:date:body")
    text = raw.decode("utf-8", "replace")
    head = text[:300] + err[:300]
    if "Permission Denial" in head or "SecurityException" in head or head.lstrip().startswith("Error"):
        fail("the phone refused to share SMS over USB (Android blocks this on some versions). "
             "Nothing was saved.")
    return text


def parse_dump(text: str) -> list[tuple[str, str, str]]:
    """Returns (address, date, body) rows. Body is the last column, so it may hold commas, newlines or 'date='."""
    rows = []
    for chunk in ROW_SPLIT_RX.split(text):
        if not chunk.strip():
            continue
        m = ROW_RX.match(chunk.rstrip("\r\n"))
        if not m:
            continue
        _, address, date, body = m.groups()
        rows.append((address.strip(), date, body.replace("\r\n", "\n")))
    return rows


def is_personal(address: str) -> bool:
    a = address.strip()
    return a == "" or a.upper() == "NULL" or PHONE_RX.match(a) is not None or not re.search(r"[A-Za-z]", a)


def escape(s: str) -> str:
    return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--adb")
    ap.add_argument("--from-file", help="parse a saved 'content query' dump instead of the phone")
    ap.add_argument("--out-dir", default=str(DEFAULT_OUT))
    args = ap.parse_args()

    out_dir = Path(args.out_dir).expanduser().resolve()
    if out_dir == REPO_ROOT or REPO_ROOT in out_dir.parents:
        fail("the private folder must be outside the repository.")

    try:
        if args.from_file:
            text = Path(args.from_file).read_text(encoding="utf-8")
        else:
            adb_path = find_adb(args.adb)
            check_device(adb_path)
            text = query_inbox(adb_path)

        rows = parse_dump(text)
        if not rows:
            fail("no messages could be read (the inbox is empty or the phone refused). Nothing was saved.")
        kept = [r for r in rows if not is_personal(r[0])]

        out_dir.mkdir(parents=True, exist_ok=True)
        out_file = out_dir / RAW_NAME
        with open(out_file, "w", encoding="utf-8", newline="\n") as f:
            for address, date, body in kept:
                f.write(f"{escape(address)}\t{date}\t{escape(body)}\n")
    except SystemExit:
        raise
    except Exception as e:  # never print the exception text: it can quote message content
        fail(f"unexpected {type(e).__name__}; nothing printed to protect message content.")
        return

    print(f"messages read: {len(rows)}")
    print(f"dropped (from phone numbers): {len(rows) - len(kept)}")
    print(f"kept (from bank/business senders): {len(kept)}")
    print(f"saved to: {out_file}")


if __name__ == "__main__":
    main()
