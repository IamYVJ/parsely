# Parsely

An Android app that reads your SMS and sorts bank and card messages into categories you choose.
Tag a sender (for example `HSBCIN`) as **HSBC Credit Card**, and that category shows only its
transactions: credit or debit, amount, merchant or place, account, and time, with monthly totals.

Everything stays on the phone. The only permission the app asks you for is `READ_SMS`, and it has no internet
permission. It also lists `USE_BIOMETRIC` and `USE_FINGERPRINT`, which Android grants without asking, for the
optional app lock. Data leaves the app only in a file you make yourself: a CSV export that you share, or a backup
that you save where you choose.

## Install

Website: https://iamyvj.github.io/parsely/

1. Download `parsely-0.6.0.apk` from the [latest release](../../releases/latest) on your phone.
2. Open it and allow installing from that source. Google Play Protect may warn because the app reads SMS
   and is not from the Play Store; choose **Install anyway**.
3. Open Parsely and allow SMS access.

## Using it

- **Tag senders**: pick a sender and put it in an existing category or a new one. Bank headers such as
  `AD-HSBCIN` and `VM-HSBCIN-S` count as one sender (`HSBCIN`), and phone numbers match with or without `+91`.
- **Suggested categories**: bank senders that aren't tagged yet are offered in one tap, grouped by bank. A bank
  with no category gets a new one named after it ("HDFC Bank"), or an existing category whose name has the bank's
  name in it. A sender follows the category of its bank's other senders, or of a card it shares with them. Only
  senders whose messages name a card or account are offered, and nothing is offered when the bank's senders are
  in different categories. Suggestions into a category you already have come first, then the banks with the most
  transactions; Home shows three, with the rest a tap away. *Add all* takes every suggestion, × hides one for good
  and *Not now* hides them all; a bank sender that turns up later is still suggested. *Undo* reverses any of these.
- **Several cards from one sender**: when a sender's messages name more than one card or account (for example
  `HDFCBK` for both a savings account `XX1234` and a credit card `XX5678`), its tag dialog offers
  *Together* (the whole sender in one category) or *Split by card* (each card or account in its own category,
  with *Everything else* for other cards and messages that name none).
- **Cards**: in the tag dialog, each card's menu lets you name it (shown instead of `XX1234` everywhere),
  mark it as the same card as another (for a replaced or reissued card), or separate it again. Cards seen in
  only one transaction are tucked under *Show more*, since they are often misread numbers.
- **New cards**: when a split sender starts sending messages for a card you haven't placed, it gets a *New*
  badge in Tag senders and a banner on Home. Until you place it, it goes under *Everything else*.
- Tap a transaction and choose *Move, name or merge* to open that card's tag dialog straight from a category.
- **Transfers between your own accounts**: a debit and a credit of the same amount on two of your cards or
  accounts within two days (a card bill paid from savings, say) are marked *Between your accounts*. When both
  sides are in the same view, such as *All cards*, they are left out of Spent and Received. A card's "payment
  received" message counts even when it names no card. Payments with different UPI numbers, or that name
  different people (₹500 to a shop, ₹500 from a friend), are never taken for a transfer.
- A UPI alert that names no card but names your own UPI ID ("your VPA …") is grouped under that ID.
- **Home's total**: the amount at the top of Home is what you spent this month in all your categories together. With two
  or more, the button under it picks which ones count (say every credit card). Tap the amount for the full view, called
  *Combined*. Money moved between them is left out.
- **Spent by month**: a category shows a bar chart of the six months up to the end of the period shown, for all cards
  or the one picked. Tap a bar to read its amount.
- **Available**: the latest balance or limit left the bank reported, per card under *By card*, or in the
  summary when one card is in view.
- **Correct a message**: tap a transaction and choose *Correct this message* to switch it between spent and received,
  change its amount, or say it is *Not a transaction*. The correction is kept when messages are read again, holds for
  every message about that payment, and can be undone at once or later. A message marked as not a transaction is under
  *All messages*, where *Count it again* brings it back.
- **Periods**: a category and *Spending by label* show one month at first. Tap the month to switch to a year, a
  financial year (April to March), a custom range of days (picked in a calendar, or typed) or all time; the arrows
  step to the period before or after, of the same length. Budgets show only for a single month.
- **Category**: credits and debits grouped by day, with Spent and Received for the period. Switch to
  *All messages* to also see that sender's non-transaction messages. Tap a row to see the original SMS.
  When a category holds more than one card, pick *All cards* to see them together, with a subtotal per card,
  or pick one card to see only its transactions.
- **Card bills**: statements and payment reminders ("total due, minimum due, due date") for cards in your
  categories show on Home: what is left to pay and by when. Credits on that card after the bill arrived count as
  payments, so the bill turns *Paid* once they cover it. A credit that names no card counts when the bank has
  bills for only one card. A bank that sends bills and payment alerts from different sender IDs counts as one. Unpaid bills stay for 75 days; paid ones until a week after their due date.
- **Budgets**: *Set monthly budget* in a category's menu sets a spending limit in rupees. Home and the
  category's month view show a bar of how much is spent, with what is left or how far over it is.
- **Top merchants**: a category lists where the money went in the period or card shown: spending per merchant,
  most first. Spellings of one merchant count together (`SWIGGY`, `Swiggy Ltd`, `PAYU*SWIGGY`, `swiggy@icici`,
  and names spaced differently). Tap a merchant to see only its transactions.
- **Labels**: give a merchant a label such as *Food* or *Travel* by tapping a transaction and choosing *Label*.
  The label applies to that merchant on every card and bank. *Spending by label* in Settings totals your
  spending per label for the period picked, with unlabelled merchants last so you can label them from there.
  Transfers between your own accounts are left out.
- **Refunds**: a refund or reversal is matched to the purchase it gives money back for: an earlier debit on the
  same card (or from the same bank, when the refund names no card) within 60 days, of the same amount, or part
  of a larger purchase at the same merchant. A matched refund lowers Spent in the month it arrives rather than
  adding to Received, and comes off its merchant and label; the purchase shows *Refunded*. When refunds come to
  more than was spent, Spent is ₹0 and a line under it says how much more. A refund with no
  purchase found (such as a tax refund) stays under Received. Notices that a refund "will be credited" are not
  counted as refunds, and a refund is never taken for a card bill payment or a transfer.
- **Subscriptions**: *Subscriptions* in Settings lists payments charged about every month, three months or
  year at one merchant (25 to 35, 80 to 100 or 350 to 380 days apart, within 10% of the last amount), with when the
  next charge is expected and a total for each. It takes three charges in a row to find one, or two for a yearly plan.
  Frequent orders from one shop don't count. A plan with no charge for more than 10 days past its expected date (20 if
  paid every three months, 30 if yearly) moves to *May have stopped*, and drops out about four months later.
- **Export to CSV**: a category's menu shares the transactions shown (the period, the card picked and
  the merchant picked) as a CSV file, through Android's share sheet, so you choose where it goes. Columns: date,
  time, type, amount, currency, merchant, card, sender, category, label and a note for transfers and refunds.
  Cells that a spreadsheet would run as a formula are written as text. The file is kept in the app's cache, and
  each export replaces the last.
- **Late messages**: a message that arrives late, say because the phone was off, counts on the day it was sent, so a
  payment on the 31st stays in its month.
- **Deleted messages**: a transaction in your categories stays after its SMS is deleted, and says *Message deleted*. To
  do this the app keeps its own copy of those messages, in storage only it can read, from the next time you open it.
  Turn off *Keep transactions of deleted messages* in Settings to stop, which also removes the copies. Uninstalling
  the app removes them too, and a backup doesn't include them.
- **Backup**: *Save a backup* in Settings writes your categories, tags, card names, budgets, labels and corrections
  to a file, in the folder you pick. *Restore a backup* reads one back, on this phone or a new one: it shows what the
  file holds, replaces what is set up now, and can be undone. A damaged file changes nothing. The file has no messages
  or transactions in it, but it does name your senders, the last digits of your cards and the merchants you labelled, and
  it isn't encrypted, so keep it somewhere private. The app lock setting is not part of it.
- **App lock**: *Lock with fingerprint or PIN* in Settings makes the app ask for your fingerprint, face or
  screen lock when it opens, and again after it has been in the background for 30 seconds. It is off by default,
  and turning it on or off asks for the same sign-in first. While it is on, the app's screens are hidden from the
  recent apps view and screenshots. If the phone's screen lock is removed, the app lock turns itself off.
- **Home's menu** (the three dots) has *Settings*, *FAQs*, *Support* and *Refresh*. Support links to this project's GitHub issues
  and the developer's LinkedIn; links open outside the app, as the app itself has no internet access.
- **Search**: the search button on Home finds transactions in your categories, across every month, by merchant,
  card, sender, category, label or message text. A number such as `1299` or `₹1,299` also finds that amount (to the rupee;
  `1299.50` finds that exact amount). Every word must match, so `swiggy 450` finds only Swiggy orders of ₹450.
- OTPs, offers, bill reminders and declined transactions are left out of the transaction list. So is a second
  message about a payment that is already there (the same UPI or NEFT number and amount); *All messages* shows it.

## Build

Requires JDK 17 and the Android SDK (API 35).

```
./gradlew testDebugUnitTest   # all tests, screen tests included (Robolectric, no emulator needed)
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

The parser (`parse/`), tagging and card rules (`data/`, apart from `TagStore`, `SmsRepository`, `HistoryStore` and `Backup`) and
screen state (`model/`) are plain Kotlin. Their tests also run without the Android SDK:

```
./gradlew -p tools/sms-lab/eval test
```

New bank formats can be added with a test in `TransactionParserTest`.
