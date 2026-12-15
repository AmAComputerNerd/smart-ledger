package dev.amacomputernerd.smartledger

import android.view.View
import android.widget.DatePicker
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.platform.app.InstrumentationRegistry
import dev.amacomputernerd.smartledger.data.LedgerDatabase
import dev.amacomputernerd.smartledger.domain.Direction
import dev.amacomputernerd.smartledger.domain.Split
import dev.amacomputernerd.smartledger.ui.LedgerApp
import dev.amacomputernerd.smartledger.ui.LedgerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.rules.ExternalResource
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class LedgerUiTest {
    @get:Rule(order = 1) val compose = createComposeRule()
    private val database = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, LedgerDatabase::class.java
    ).build()
    private val settingsFile = File.createTempFile(
        "ledger-test", ".preferences_pb", InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
    )
    private val settingsJob = SupervisorJob()
    private val store = PreferenceDataStoreFactory.create(
        scope = CoroutineScope(Dispatchers.IO + settingsJob)
    ) { settingsFile }
    private var resetRequests = 0
    private val model = LedgerViewModel(database, store) {
        resetRequests++
        false
    }

    @get:Rule(order = 0)
    val databaseLifetime = object : ExternalResource() {
        override fun after() {
            database.close()
            runBlocking { settingsJob.cancelAndJoin() }
            settingsFile.delete()
        }
    }

    private fun awaitText(text: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun resetRequiresBothConfirmationsAndCancellationStartsOver() {
        compose.setContent { LedgerApp(model) }
        awaitText("Overview")
        compose.onNodeWithText("Settings").performClick()
        val reset = compose.onNodeWithText("Reset all app data")
        val first = compose.onNodeWithText("Are you sure you want to reset all app data?")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Reset all app data"))
        reset.performScrollTo().performClick()
        first.assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        reset.performClick()
        compose.onNodeWithText("Yes").performClick()
        compose.onNodeWithText("Are you REALLY sure? You can't get this back!").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        reset.performClick()
        first.assertIsDisplayed()
        compose.onNodeWithText("Yes").performClick()
        assertEquals(0, resetRequests)
        compose.onNodeWithText("Yes, delete everything").performClick()
        compose.onNodeWithText("Android could not reset SmartLedger", substring = true).assertIsDisplayed()
        assertEquals(1, resetRequests)
    }

    @Test
    fun legacyThemeBecomesOneSavedPresetWithoutLosingSortOrder() {
        val theme = stringPreferencesKey("theme")
        val accent = stringPreferencesKey("accent")
        val sort = stringPreferencesKey("people_order")
        runBlocking {
            store.edit {
                it[theme] = "DARK"
                it[accent] = "INDIGO"
                it[sort] = "RECENT"
            }
        }
        compose.setContent { LedgerApp(model) }
        awaitText("Overview")
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Simple Dark").assertIsSelected()
        compose.onNodeWithText("Simple themes").assertExists()
        compose.onNodeWithText("Creative themes").assertExists()
        for (name in listOf("Simple Light", "Simple Midnight", "Firefox", "Ocean", "Space", "Furry")) {
            compose.onNodeWithText(name).performScrollTo().performClick()
            compose.waitUntil(5000) {
                compose.onAllNodes(hasText(name) and isSelected()).fetchSemanticsNodes().isNotEmpty()
            }
        }
        val saved = runBlocking { store.data.first() }
        assertEquals("FURRY", saved[theme])
        assertEquals(null, saved[accent])
        assertEquals("RECENT", saved[sort])
    }

    @Test
    fun settingsApplyAcrossTabsAndClearRestoresChosenSort() {
        val ledger = database.ledger()
        runBlocking {
            val alex = ledger.addPerson("Alex")
            val sam = ledger.addPerson("Sam")
            ledger.saveExpense("Dinner", 1200, Direction.INCOMING, Split.Equal(listOf(alex)))
            ledger.saveExpense("Coffee", 200, Direction.OUTGOING, Split.Equal(listOf(sam)))
        }
        compose.setContent { LedgerApp(model) }
        awaitText("Overview")
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("System (default)").assertIsSelected()
        compose.onNodeWithText("Ocean").performClick()
        compose.waitUntil(5000) {
            compose.onAllNodes(hasText("Ocean") and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Transaction order").performScrollTo().performClick()
        compose.onNodeWithText("Highest amount").performClick()
        compose.onNodeWithText("People order").performScrollTo().performClick()
        compose.onNodeWithText("Name Z-A").performClick()
        compose.waitUntil(5000) {
            compose.onAllNodes(hasText("People order") and hasText("Name Z-A")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Transactions").performClick()
        compose.onNodeWithText("Clear all").assertDoesNotExist()
        check(compose.onNodeWithText("Dinner").fetchSemanticsNode().boundsInRoot.top <
            compose.onNodeWithText("Coffee").fetchSemanticsNode().boundsInRoot.top)
        compose.onNodeWithText("People").performClick()
        compose.onNodeWithContentDescription("Sort people").performClick()
        compose.onNodeWithText("Name A-Z").performClick()
        compose.onNodeWithText("Clear all").performClick()
        check(compose.onNodeWithText("Sam").fetchSemanticsNode().boundsInRoot.top <
            compose.onNodeWithText("Alex").fetchSemanticsNode().boundsInRoot.top)
        compose.onNodeWithText("Clear all").assertDoesNotExist()
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Ocean").performScrollTo().assertIsSelected()
    }

    @Test
    fun peopleSearchIncludesArchivedMatchesAndRetainsControls() {
        val ledger = database.ledger()
        runBlocking {
            ledger.addPerson("Alex")
            ledger.archivePerson(ledger.addPerson("Ali"))
        }
        compose.setContent { LedgerApp(model) }
        awaitText("Overview")
        compose.onNodeWithText("People").performClick()
        compose.onNodeWithText("Ali").assertDoesNotExist()
        compose.onNodeWithText("Search people").performTextInput("AL")
        compose.onNodeWithText("Search people").performImeAction()
        compose.onNodeWithText("Ali").assertExists()
        compose.onNodeWithContentDescription("Collapse archived people").performClick()
        compose.onNodeWithText("Ali").assertDoesNotExist()
        compose.onNodeWithText("Settled").performClick()
        compose.onNodeWithContentDescription("Sort people").performClick()
        compose.onNodeWithText("Recently added").performClick()
        compose.onNodeWithText("Alex").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("People").performClick()
        compose.onNodeWithText("Search people").assert(hasText("AL"))
        compose.onNodeWithText("Settled").assertIsSelected()
        compose.onNodeWithText("Recently added").assertExists()
        compose.onNodeWithText("Clear all").performClick()
        compose.onNodeWithText("All").assertIsSelected()
        compose.onNodeWithText("Recently added").assertDoesNotExist()
    }

    @Test
    fun transactionSearchCombinesFiltersAndSurvivesNavigation() {
        val ledger = database.ledger()
        runBlocking {
            val alex = ledger.addPerson("Alex")
            val sam = ledger.addPerson("Sam")
            ledger.saveExpense("Dinner", 1200, Direction.INCOMING, Split.Equal(listOf(alex, sam)))
            ledger.saveExpense("Coffee", 200, Direction.OUTGOING, Split.Equal(listOf(alex)))
        }
        compose.setContent { LedgerApp(model) }
        awaitText("Overview")
        compose.onNodeWithText("Transactions").performClick()
        compose.onNodeWithText("Search transactions").performTextInput("sam")
        compose.onNodeWithText("Coffee").assertDoesNotExist()
        compose.onNodeWithText("Search transactions").performImeAction()
        compose.onNodeWithText("Paid").performClick()
        compose.onNodeWithText("No matching transactions.").assertExists()
        compose.onNodeWithText("Outstanding").performClick()
        compose.onNodeWithContentDescription("Filters").performClick()
        compose.onNodeWithText("Incoming").performClick()
        compose.onNodeWithText("Apply filters").performClick()
        compose.onNodeWithText("Apply filters").assertDoesNotExist()
        compose.onNodeWithText("Built by AmAComputerNerd").assertIsDisplayed()
        compose.onNodeWithText("Dinner").performClick()
        compose.onNodeWithText("Built by AmAComputerNerd").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("Transactions").performClick()
        compose.onNodeWithText("Search transactions").assert(hasText("sam"))
        compose.onNodeWithText("Outstanding").assertIsSelected()
        compose.onNodeWithContentDescription("Clear search").performClick()
        compose.onNodeWithText("Coffee").assertDoesNotExist()
        compose.onNodeWithText("Clear all").performClick()
        compose.onNodeWithText("Coffee").assertExists()
    }

    @Test
    fun personLedgerShowsOnlyTheirShareAndSettlesOnlyThem() {
        val ledger = database.ledger()
        val alex = runBlocking { ledger.addPerson("Alex") }
        val sam = runBlocking { ledger.addPerson("Sam") }
        runBlocking {
            ledger.saveExpense("Dinner", 1200, Direction.INCOMING, Split.Equal(listOf(alex, sam)))
            ledger.saveExpense("Coffee", 200, Direction.OUTGOING, Split.Equal(listOf(alex)))
        }
        compose.setContent { LedgerApp(model) }
        awaitText("2 outstanding")
        compose.onNode(hasText("Alex") and hasText("2 outstanding")).performClick()
        compose.onNodeWithText("+$4.00").assertExists()
        compose.onNode(hasText("Dinner") and hasText("+$6.00")).performClick()
        compose.onNodeWithText("Outstanding: $12.00").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Add transaction").performClick()
        compose.onNodeWithText("Alex").assertIsOn()
        compose.onNodeWithText("Sam").assertIsOff()
        compose.onNodeWithContentDescription("Back").performClick()
        awaitText("Dinner")
        compose.onNodeWithText("Settle up").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Settle up").performClick()
        compose.onNodeWithText("Mark all as paid").performClick()
        awaitText("Settled")
        compose.onNodeWithText("Settle up").assertIsNotEnabled()
        assertEquals(listOf(0L, 600L), runBlocking { ledger.balances().first().map { it.netCents } })
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("People").performClick()
        compose.onNodeWithText("Alex").performClick()
        compose.onNodeWithContentDescription("Manage person").performClick()
        compose.onNodeWithText("Rename").performClick()
        compose.onNodeWithText("Name").performTextReplacement("Alex Smith")
        compose.onNodeWithText("Save").performClick()
        awaitText("Alex Smith")
        compose.onNodeWithContentDescription("Manage person").performClick()
        compose.onNodeWithText("Archive").performClick()
        awaitText("Archived")
        compose.onNodeWithContentDescription("Manage person").performClick()
        compose.onNodeWithText("Restore").performClick()
        awaitText("Add transaction")
    }

    @Test
    fun footerCentersAddAndPlacesSettingsAfterPeople() {
        compose.setContent { LedgerApp(model) }
        awaitText("Overview")
        val add = compose.onNodeWithContentDescription("New transaction")
        add.assertWidthIsEqualTo(56.dp)
        val center = add.fetchSemanticsNode().boundsInRoot.center
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertEquals(root.center.x, center.x, 1f)
        val people = compose.onNodeWithText("People").fetchSemanticsNode().boundsInRoot
        val settings = compose.onNodeWithText("Settings")
        check(center.y in people.top..people.bottom && center.x < people.left)
        check(people.right <= settings.fetchSemanticsNode().boundsInRoot.left)
        settings.performClick()
        compose.onNodeWithText("Appearance").assertIsDisplayed()
        compose.onNodeWithText("Built by AmAComputerNerd").assertIsDisplayed()
        add.performClick()
        compose.onNodeWithText("New transaction").assertIsDisplayed()
        compose.onNodeWithText("Built by AmAComputerNerd").assertDoesNotExist()
    }

    @Test
    fun createGroupAndAddItsActiveMembersWithoutDuplicates() {
        val ledger = database.ledger()
        val ben = runBlocking {
            ledger.addPerson("Alex")
            ledger.addPerson("Sam")
            ledger.addPerson("Ben")
        }
        compose.setContent { LedgerApp(model) }
        awaitText("Overview")
        compose.onNodeWithText("People").performClick()
        compose.onNodeWithText("Saved groups").performClick()
        compose.onNodeWithText("New group").performClick()
        compose.onNodeWithText("Group name").performTextInput("Housemates")
        fun member(name: String) = compose.onNode(hasText(name) and isToggleable())
        member("Sam").performClick()
        compose.onNodeWithText("Save group").assertIsNotEnabled()
        member("Alex").performClick()
        member("Ben").performClick()
        compose.onNodeWithText("Save group").performClick()
        awaitText("Housemates")
        compose.onNodeWithText("Close").performClick()
        runBlocking { ledger.archivePerson(ben) }
        compose.onNodeWithContentDescription("New transaction").performClick()
        compose.onNodeWithText("Amount").performTextInput("10.01")
        compose.onNodeWithText("Description").performTextInput("Lunch")
        member("Alex").performScrollTo().performClick()
        compose.onNodeWithText("Add from group").performScrollTo().performClick()
        compose.onNodeWithText("1 archived").assertExists()
        compose.onNodeWithText("Housemates").performClick()
        member("Alex").assertIsOn().assert(hasText("$5.01"))
        member("Sam").assertIsOn().assert(hasText("$5.00"))
        compose.onNodeWithText("Save transaction").performScrollTo().performClick()
        awaitText("Saved groups")
        compose.onNodeWithText("Saved groups").performClick()
        awaitText("Housemates")
        compose.onNodeWithText("Housemates").performClick()
        compose.onNodeWithText("Delete group").performClick()
        compose.onNodeWithText("Delete").performClick()
        awaitText("Save people you often split expenses with.")
        assertEquals(emptyList<Long>(), runBlocking { ledger.groups().first().map { it.group.id } })
        assertEquals(2, runBlocking { ledger.history().first().single().shares.size })
    }

    @Test
    fun recentTransactionKeepsFullTotalAsPeoplePay() {
        val ledger = database.ledger()
        val (id, alex, sam) = runBlocking {
            val alex = ledger.addPerson("Alex")
            val sam = ledger.addPerson("Sam")
            val id = ledger.saveExpense("Dinner", 1200, Direction.INCOMING, Split.Equal(listOf(alex, sam)))
            Triple(id, alex, sam)
        }
        compose.setContent { LedgerApp(model) }
        awaitText("Overview")
        fun checkRow(status: String) {
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Dinner"))
            awaitText(status)
            compose.onNode(hasText("Dinner") and hasText(status)).assert(hasText("+$12.00"))
        }
        checkRow("Unpaid")
        runBlocking { ledger.setPaid(id, alex, true) }
        checkRow("1 of 2 paid")
        compose.onNodeWithText("Dinner").performClick()
        awaitText("Outstanding: $6.00")
        compose.onNodeWithContentDescription("Back").performClick()
        awaitText("Overview")
        runBlocking { ledger.setPaid(id, sam, true) }
        checkRow("Paid")
    }

    @Test
    fun editPreservesPaidRemainderAndDeleteRequiresConfirmation() {
        val ledger = database.ledger()
        val date = LocalDate.of(2024, 2, 29)
        val original = runBlocking {
            val alex = ledger.addPerson("Alex")
            val sam = ledger.addPerson("Sam")
            val id = ledger.saveExpense("Dinner", 1001, Direction.INCOMING, Split.Equal(listOf(sam, alex)),
                transactionDate = date)
            ledger.setPaid(id, sam, true)
            ledger.archivePerson(sam)
            ledger.details(id).first()!!
        }
        compose.setContent { LedgerApp(model) }
        awaitText("Overview")
        compose.onNodeWithText("Transactions").performClick()
        awaitText("Dinner")
        compose.onNodeWithText("1 of 2 paid").assertIsDisplayed()
        compose.onNodeWithText("Dinner").performClick()
        compose.onNodeWithText("Transaction details").assertIsDisplayed()
        compose.onNodeWithText(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))).assertIsDisplayed()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("Edit transaction").assertIsDisplayed()
        compose.onNodeWithText("Transactions").assertDoesNotExist()
        compose.onNodeWithText("Description").performTextReplacement("Discard this")
        compose.onNodeWithContentDescription("Back").performClick()
        awaitText("Transaction details")
        compose.onNodeWithText("Dinner").assertIsDisplayed()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("Transaction date: ${date.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}")
            .performScrollTo().performClick()
        val corrected = date.minusDays(1)
        onView(isAssignableFrom(DatePicker::class.java)).perform(object : ViewAction {
            override fun getConstraints() = isAssignableFrom(DatePicker::class.java)
            override fun getDescription() = "Select $corrected"
            override fun perform(controller: UiController, view: View) {
                (view as DatePicker).updateDate(corrected.year, corrected.monthValue - 1, corrected.dayOfMonth)
            }
        })
        onView(withId(android.R.id.button1)).perform(click())
        compose.onNodeWithText("Paid · $5.01").assertExists()
        compose.onNodeWithText("I owe them").assertIsNotEnabled()
        compose.onNodeWithText("Description").performTextReplacement("Lunch")
        compose.onNodeWithText("Amount").performTextReplacement("12.01")
        compose.onNodeWithText("Save changes").assertIsNotEnabled()
        compose.onNodeWithText("Custom").performScrollTo().performClick()
        compose.onNodeWithText("Share for Alex").performScrollTo().performTextReplacement("7.00")
        compose.onNodeWithText("Save changes").assertIsDisplayed().performClick()
        awaitText("Outstanding: $7.00")
        val updated = runBlocking { ledger.history().first().single() }
        assertEquals(original.expense.id, updated.expense.id)
        assertEquals(corrected, updated.expense.transactionDate)
        assertEquals("Lunch", updated.expense.description)
        assertEquals(original.shares.single { it.paidAt != null }, updated.shares.single { it.paidAt != null })
        compose.onNodeWithText("Delete transaction").performScrollTo().performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Outstanding: $7.00").assertExists()
        compose.onNodeWithText("Delete transaction").performScrollTo().performClick()
        compose.onNodeWithText("Delete transaction?").assertExists()
        compose.onNodeWithText("Delete").performClick()
        awaitText("Tap + to record your first transaction.")
        assertEquals(0L, runBlocking { ledger.overview().first().netCents })
    }

    @Test
    fun personalShareCanBeEditedButNotMarkedUnpaid() {
        runBlocking { database.ledger().addPerson("Alex") }
        compose.setContent { LedgerApp(model) }
        awaitText("Overview")
        compose.onNodeWithContentDescription("New transaction").performClick()
        compose.onNodeWithText("Amount").performTextInput("10.01")
        compose.onNodeWithText("Description").performTextInput("Coffee")
        val me = compose.onNodeWithText("Me")
        me.assertIsOff().performScrollTo().performClick()
        val save = compose.onNodeWithText("Save transaction")
        save.assertIsNotEnabled()
        compose.onNodeWithText("Alex").performScrollTo().performClick()
        compose.onNodeWithText("Your share: $5.01").assertExists()
        compose.onNodeWithText("Owed to you: $5.00").assertExists()
        compose.onNodeWithText("Custom").performScrollTo().performClick()
        compose.onNodeWithText("My share").performScrollTo().performTextReplacement("4.01")
        save.assertIsNotEnabled()
        compose.onNodeWithText("Share for Alex").performScrollTo().performTextReplacement("6.00")
        save.performScrollTo().performClick()
        awaitText("Overview")
        compose.onNodeWithText("Transactions").performClick()
        awaitText("Coffee")
        compose.onNodeWithText("Coffee").assert(hasText("$10.01") and hasText("Unpaid") and
            hasText("$6.00 outstanding")).performClick()
        compose.onNodeWithText("Me · $4.01").assertExists()
        compose.onNodeWithContentDescription("Your share is always paid").assertHasNoClickAction()
        compose.onNodeWithText("Edit").performClick()
        me.assertIsOn()
        compose.onNodeWithText("My share").assert(hasText("4.01"))
        compose.onNodeWithText("I owe them").performClick()
        me.assertDoesNotExist()
        compose.onNodeWithText("Alex").assert(hasText("$10.01"))
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Mark as paid").performScrollTo().performClick()
        awaitText("Outstanding: $0.00")
    }

    @Test
    fun customSplitRequiresAnExactTotal() {
        val ledger = database.ledger()
        runBlocking {
            ledger.addPerson("Alex")
            ledger.addPerson("Sam")
        }
        compose.setContent { LedgerApp(model) }
        awaitText("Overview")
        compose.onNodeWithContentDescription("New transaction").performClick()
        compose.onNodeWithText("Amount").performTextInput("10.01")
        compose.onNodeWithText("Description").performTextInput("Dinner")
        awaitText("Alex")
        compose.onNodeWithText("Alex").performScrollTo().performClick()
        compose.onNodeWithText("Sam").performScrollTo().performClick()
        compose.onNodeWithText("$5.01").assertExists()
        compose.onNodeWithText("Custom").performScrollTo().performClick()
        compose.onNodeWithText("Share for Alex").assert(hasText("5.01"))
        compose.onNodeWithText("Share for Sam").assert(hasText("5.00"))
        compose.onNodeWithText("Save transaction").assertIsEnabled()
        compose.onNodeWithText("Share for Alex").performScrollTo().performTextReplacement("4.75")
        compose.onNodeWithText("Save transaction").assertIsNotEnabled()
        compose.onNodeWithText("Share for Sam").performScrollTo().performTextReplacement("5.26")
        compose.onNodeWithText("Save transaction").performScrollTo().performClick()
        awaitText("+$4.75")
        assertEquals(listOf(475L, 526L), runBlocking { ledger.balances().first().map { it.netCents } })
    }

    @Test
    fun recordAndSettleOutgoingExpense() {
        compose.setContent { LedgerApp(model) }
        awaitText("Overview")
        compose.onNodeWithText("People").performClick()
        compose.onNodeWithText("Add person").performClick()
        compose.onNodeWithText("Name").performTextInput("Alex")
        compose.onNodeWithText("Add").performClick()
        awaitText("Alex")
        compose.onNodeWithContentDescription("New transaction").performClick()
        compose.onNodeWithText("I owe them").performClick()
        compose.onNodeWithText("Amount").performTextInput("12.05")
        compose.onNodeWithText("Description").performTextInput("Lunch")
        compose.onNodeWithText("Alex").performScrollTo().performClick()
        compose.onNodeWithText("Save transaction").performScrollTo().performClick()
        awaitText("-$12.05")
        compose.onNodeWithText("Transactions").performClick()
        awaitText("Lunch")
        compose.onNodeWithText("Unpaid").assertIsDisplayed()
        compose.onNodeWithText("Lunch").performClick()
        compose.onNodeWithText("Mark as paid").performClick()
        awaitText("Outstanding: $0.00")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Home").performClick()
        awaitText("Paid")
        compose.onNodeWithText("Paid").assertIsDisplayed()
        compose.onAllNodesWithText("$0.00").assertCountEquals(3)
    }
}
