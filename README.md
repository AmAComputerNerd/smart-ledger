<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.webp" width="112" alt="SmartLedger app icon">
</p>

<h1 align="center">SmartLedger</h1>

<p align="center">
  <strong>Who paid for dinner? Who still owes you for tickets?</strong><br>
  A pocket ledger for Android that remembers the small stuff so you don't need to.
</p>

<p align="center">
  <strong>Android 10+</strong> &nbsp; / &nbsp; Kotlin &nbsp; / &nbsp; Jetpack Compose &nbsp; / &nbsp; AUD
</p>

SmartLedger keeps track of money you owe and money owed to you. It's a personal tracker, not a replacement for your banking app. Settle up however you like, then mark it paid.

## One payment, three friends, two ways to split

You cover a **$100 payment** for yourself and three friends. Your share is $25, so tap **+**, select **They owe me**, and enter **$75**. Choose **Equal** for $25 each, or switch to **Custom** and tweak the prefilled shares. Here's what a custom split looks like after Issac pays:

| Person | Their share | What happened | Still owed |
| --- | ---: | --- | ---: |
| Issac | $25.00 | Paid you back | $0.00 |
| Tristina | $30.01 | Still outstanding | $30.01 |
| Justine | $19.99 | Still outstanding | $19.99 |
| **Total** | **$75.00** | **1 of 3 paid** | **$50.00** |

If Tristina also bought you a $10 ticket, log it under **I owe them**. Tristina's ledger now shows **+$20.01**. Both entries stay visible, so you can see exactly how you got there.

## Around the app

| Tab | What you'll find |
| --- | --- |
| **Home** | Net balance, totals in both directions, outstanding balances and recent activity. |
| **Transactions** | Choose a date when recording an expense or correct it later. Search descriptions or names, filter by amount, participant, direction or payment status, and mark shares paid or unpaid. |
| **People** | See each person's share of group expenses, manage saved groups, settle outstanding shares or archive a settled person. |
| **Settings** | Choose default sort orders and a theme: System, Simple Light, Simple Dark, Simple Midnight, Firefox, Ocean, Space or Furry. |

**A positive balance means you're owed money. A negative balance means you owe money.** A zero balance can mean two unpaid expenses cancel each other out. Check the payment badges before assuming everyone's settled.

> [!IMPORTANT]
> SmartLedger works offline. Your ledger lives on this device and is excluded from Android cloud backup and device transfer. There's no manual backup yet. Clearing app storage, uninstalling or losing the device can permanently erase your records.

## Run it locally

Open the repository root in [Android Studio](https://developer.android.com/studio). Install **Android SDK Platform 37** through SDK Manager and use a phone or emulator running **API 29 or later**. The Gradle daemon is configured for **JDK 25**.

Sync Gradle, select the `app` configuration and press **Run**. Or use the included wrapper:

```sh
./gradlew :app:assembleDebug
./gradlew :app:installDebug
```

The debug APK lands in `app/build/outputs/apk/debug/app-debug.apk`. On Windows, use `gradlew.bat`.

### Development

SmartLedger is a single Android module. [Compose screens](app/src/main/java/dev/amacomputernerd/smartledger/ui) observe Room queries through `LedgerViewModel`. [Room](app/src/main/java/dev/amacomputernerd/smartledger/data) stores people, expenses and shares. [Split calculations](app/src/main/java/dev/amacomputernerd/smartledger/domain/Split.kt) use integer cents, and DataStore keeps appearance and sorting preferences separate from the ledger.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:connectedDebugAndroidTest  # Requires a connected test device or emulator
```

See [AGENTS.md](AGENTS.md) for project conventions and the rules behind balances and settlements.

## What's next

Immediate roadmap, in order:

1. **Editable transaction dates** (complete) — record a past expense or correct its date later.
2. **Saved groups** (complete) — create or edit a group under **People → Saved groups**. Use **Add from group** in a transaction to add its active members without duplicates. Adjust the selection or split as usual. Changing a group never changes existing transactions.
3. **Payment reminders** — optional local notifications for outstanding payments.

Everything else is deferred, including backup and restore, CSV export, undo, About and splash screens, release preparation, partial repayments, multiple currencies, biometric lock, widgets, recurring transactions, receipts, analytics, categories and extended themes.

## Credits

Built by **AmAComputerNerd**. App icon artwork credited to **Gigi3731 on Tenor**. [Manrope](app/src/main/assets/licenses/Manrope-OFL.txt) is bundled under the SIL Open Font License 1.1.
