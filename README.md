# Parsely

An Android app that reads your SMS and sorts bank and card messages into categories you choose.
Tag a sender (for example `HSBCIN`) as **HSBC Credit Card**, and that category shows only its
transactions: credit or debit, amount, merchant or place, account, and time, with monthly totals.

Everything stays on the phone. The app only asks for `READ_SMS` and has no internet permission.

## Install

1. Open the latest run of [Build APK](../../actions/workflows/build.yml) and download the `parsely-apk` artifact.
2. Unzip it and copy `app-release.apk` to your phone.
3. Open it and allow installing from that source. Google Play Protect may warn because the app reads SMS
   and is not from the Play Store; choose **Install anyway**.
4. Open Parsely and allow SMS access.

## Using it

- **Tag senders**: pick a sender and put it in an existing category or a new one. Bank headers such as
  `AD-HSBCIN` and `VM-HSBCIN-S` count as one sender (`HSBCIN`), and phone numbers match with or without `+91`.
- **Category**: credits and debits grouped by day, with Spent and Received for the month. Switch to
  *All messages* to also see that sender's non-transaction messages. Tap a row to see the original SMS.
- OTPs, offers, bill reminders and declined transactions are left out of the transaction list.

## Build

Requires JDK 17 and the Android SDK (API 35).

```
./gradlew testDebugUnitTest   # parser tests
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

The transaction parser lives in `app/src/main/java/dev/parsely/app/parse/` and is plain Kotlin,
so new bank formats can be added with a test in `TransactionParserTest`.
