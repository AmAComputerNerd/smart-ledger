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

You cover a **$100 payment** for yourself and three friends. Tap **+**, select **They owe me**, enter **$100** and tick **Me** alongside your friends. Choose **Equal** for $25 each, or switch to **Custom** and tweak the prefilled shares. Here's what a custom split looks like after Issac pays:

| Person | Their share | What happened | Still owed |
| --- | ---: | --- | ---: |
| Me | $25.00 | Already covered | $0.00 |
| Issac | $25.00 | Paid you back | $0.00 |
| Tristina | $30.01 | Still outstanding | $30.01 |
| Justine | $19.99 | Still outstanding | $19.99 |
| **Total** | **$100.00** | **1 of 3 paid** | **$50.00** |

Your share is always marked paid and never counts towards balances or repayment progress. Use **Includes me** in transaction filters to find these bills. If you bought something entirely for someone else, leave **Me** unchecked. For **I owe them**, enter only what you owe.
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

## Pull requests and CI

Use [Conventional Commits](https://www.conventionalcommits.org/) for PR titles: `feat: add saved groups`, `fix(ui): correct the outstanding total` or `feat!: change the backup format`. The accepted types are `feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `build`, `ci`, `chore` and `revert`. Squash merging uses the PR title as the commit subject.

Use the same set of types for source branches: `feat/add-groups`, `ci/release-workflow` or `revert/remove-filter`. Use lowercase letters, digits and single hyphens after the slash. The branch and title types can differ. Release automation uses `release/v1.0.0` with `chore(release): v1.0.0`. Dependabot's `dependabot/` branches are exempt from the branch format.

**PR title** and **Branch name** check pull requests, including title edits. **Unit tests and lint** runs `./gradlew :app:test :app:lintDebug` on PRs and pushes to `main`. Room and Compose instrumentation tests still require a disposable Android device. To block merges on failure, require all three checks in the `main` ruleset after their first run.

## Publishing a signed APK

### Release process

1. Run **Actions → Prepare release → Run workflow** on `main`. Select `initial` for **1.0.0**. Afterwards choose `patch`, `minor` or `major` (from 1.0.0: 1.0.1, 1.1.0 or 2.0.0). PR titles do not choose the bump.
2. Review the `release/vX.Y.Z` PR. It updates `gradle.properties` and increments Android's version code, including for the initial release. If prompted, select **Approve workflows to run** for the bot-created PR.
3. Squash merge the PR to publish. **Publish release** checks the merged version, runs tests and lint, and builds the APK. A separate job signs and verifies it, then publishes `SmartLedger-vX.Y.Z.apk` on the GitHub Release tagged at the exact merge commit.

The PR previews the notes. Final notes include each squash or direct commit since the previous version tag (all history for the first release), excluding the release bump itself. If publishing fails, fix the cause and rerun **Publish release** for that merge rather than bumping again.

## Deferred features

- **Transactions:** Payment reminders, partial repayments, recurring transactions, undo
- **Data and privacy:** Backup and restore, CSV export, biometric lock
- **Tracking:** Multiple currencies, receipts, categories, analytics
- **Appearance and access:** Widgets, extended themes, About and splash screens

## Credits

Built by **AmAComputerNerd**. App icon artwork credited to **Gigi3731 on Tenor**. [Manrope](app/src/main/assets/licenses/Manrope-OFL.txt) is bundled under the SIL Open Font License 1.1.
