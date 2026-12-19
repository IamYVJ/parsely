# SMS lab: tune the parser on your own messages

Runs Parsely's real parser over the bank SMS on your phone and writes a **masked**
report showing which messages it misses or reads only partly. Everything runs on
this PC.

## Privacy rules

- The exported messages go to a private folder **outside the repo**
  (default `~/parsely-private`). The scripts refuse a folder inside the repo.
- Messages from phone numbers (personal chats) are dropped before anything is
  saved. Only sender IDs with letters, such as `AD-HDFCBK`, are kept.
- The console shows counts only, never message text.
- The report is masked: every digit becomes `9`, and every word outside a banking
  allowlist becomes `X`s of the same length (see `eval/src/Mask.kt`).
  Example: `Rs.999.99 spent on your XXX Credit Card ending 9999 at XXXXXX on 99/99/99`.
- Read the report yourself before sharing it with anyone.
- Never commit anything from the private folder. Tests added to the repo use
  made-up values.

## Needs

- Android platform-tools (`adb`)
- A JDK, version 17 or newer, to run the parser
- Python 3.10 or newer

## Steps

1. On the phone, turn on **Developer options > USB debugging**, connect by USB and
   accept the prompt.
2. Export:

   ```
   python tools/sms-lab/export_sms.py
   ```

   Some Android versions don't let a computer read SMS over USB. The script
   reports this and saves nothing.
3. Build the report:

   ```
   ./gradlew -p tools/sms-lab/eval run --args="$HOME/parsely-private"
   ```

4. Read `~/parsely-private/sms-report.md`.
5. When done, delete both files and revoke USB debugging on the phone:

   ```
   python tools/sms-lab/cleanup.py
   ```
