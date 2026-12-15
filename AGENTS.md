# Working on SmartLedger

These instructions apply throughout the repository. SmartLedger is a personal, offline Android debt ledger. It records manual settlements; it does not move money. Keep ledger data on-device. Do not add network permissions, analytics, account requirements or remote services as incidental dependencies.

## Find the right layer

The app is a single Gradle module. Kotlin paths below are relative to `app/src/main/java/dev/amacomputernerd/smartledger/`.

| Change | Start here |
| --- | --- |
| Startup and dependency ownership | `MainActivity.kt` creates the ViewModel with Room and the application-scoped settings DataStore. |
| Tables, queries, writes | `data/LedgerModels.kt`, `data/LedgerDao.kt`, `data/LedgerDatabase.kt` |
| Equal and custom splits | `domain/Split.kt` |
| Screen state and write errors | `ui/LedgerViewModel.kt` |
| Tab navigation, dashboard and shared rows | `ui/LedgerApp.kt` |
| Editing and individual ledgers | `ui/ExpenseEditor.kt`, `ui/PersonDetails.kt` |
| Group management and participant shortcuts | `ui/SavedGroups.kt` |
| Search and sorting | `ui/SearchField.kt`, `ui/PeopleSearch.kt`, `ui/TransactionFilters.kt`, `ui/TransactionSearch.kt` |
| Themes, settings and currency display | `ui/LedgerDesign.kt`, `ui/LedgerSettings.kt`, `ui/SettingsScreen.kt`, `ui/Money.kt` |

Use the Gradle wrapper, Kotlin DSL and `gradle/libs.versions.toml`. The daemon uses JDK 25; Java source and target compatibility are separate settings. Keep API 29 support. Do not edit generated KSP implementations, `build/` outputs or machine-local SDK paths.

## Ledger invariants

- Store positive `Long` amounts in AUD cents. `INCOMING` means they owe the user; `OUTGOING` means the user owes them. Apply the sign once. Use `toCents`, `editableAmount` and `money` rather than parsing or calculating money with floating point.
- The full bill equals `Expense.myShareCents` plus all other shares. Me is optional and incoming-only, never a `Person` or `Share`. Exclude it from balances, payment status and progress. Require at least one other person and unique, positive allocations. `Split.allocate` gives remainder cents to Me first when included, then in selection order; preserve allocations on reopen.
- `Share.paidAt == null` means outstanding. Derive balances from unpaid shares, never from a separately stored running total. A zero net balance is **not** proof that all shares are settled.
- Use `Expense.transactionDate` (a local calendar date stored as an epoch day) for history, grouping and filters. Never derive it from `createdAt` after migration. Creation, edit and payment timestamps remain epoch milliseconds.
- A person's ledger shows their share, not the entire group expense. `settlePerson` must not change other participants' shares. Distinguish a partially settled group from a partially repaid individual share; the latter isn't supported yet.
- Use the guarded DAO operations. Keep multi-table edits atomic. Preserve creation dates and paid shares, including payment timestamps. Require payment reversal before changing a paid share or its direction. Never silently drop archived participants from historical entries.
- Archive only people with no outstanding shares. Deleting an expense cascades to its shares; keep explicit confirmation in the UI.
- Saved groups are ordered selection shortcuts, not transaction owners. Append only active members in saved order, without duplicating participants or changing existing shares in the database.

## Persistence and UI

- Treat stored enum names as persistent data. Handle legacy values when renaming directions, themes or sort options. For Room schema changes, increment the database version, register a non-destructive migration, test it and commit the new exported JSON under `app/schemas/`. Retain older schemas.
- Keep Room as the ledger source of truth. Observe flows with lifecycle-aware Compose APIs and route mutations through `LedgerViewModel`. Surface write failures to the user.
- Use the existing Material 3 theme presets and shared components. Check contrast in light, dark and true-black themes. Keep the credit/version header and centred add button on main tabs only. Payment badges belong beneath right-aligned amounts.
- Preserve tab scroll positions, searches and filters when opening details. **Clear all** restores the user's saved sort order. Home should still show recent activity regardless of the Transactions sort order.
- Use Conventional Commits PR titles and `type/kebab-case` branch names. Both use `CONVENTIONAL_TYPES` in `.github/workflows/ci.yml`. Run **Prepare release** on `main` for `Major.Minor.Patch` bumps; `.github/release.py` updates `smartLedgerVersionName` and `smartLedgerVersionCode` in `gradle.properties`. The header reads `BuildConfig.VERSION_NAME`; don't hardcode a second version. Reserve `release/vX.Y.Z` branches for publishing.

## Verify changes

Run commands from the repository root. Choose the smallest checks that exercise the change.

```sh
# Example: pure Kotlin split logic
./gradlew :app:testDebugUnitTest --tests '*SplitTest'

# Debug build, local unit tests and lint
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug

# Room and Compose tests on a disposable emulator
./gradlew :app:connectedDebugAndroidTest
```

Use `app/src/test/` for calculations and filter behaviour, and `app/src/androidTest/` for Room transactions, navigation and settings. Prefer existing fixtures in `LedgerDatabaseTest` and `LedgerUiTest`. Use synthetic people and transactions, never a real ledger. If multiple devices are connected, target the test emulator with `ANDROID_SERIAL`. Do not clear, uninstall or overwrite a user's installed app to run tests.
