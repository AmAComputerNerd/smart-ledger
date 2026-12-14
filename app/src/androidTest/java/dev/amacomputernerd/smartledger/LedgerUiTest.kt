package dev.amacomputernerd.smartledger

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import dev.amacomputernerd.smartledger.data.LedgerDatabase
import dev.amacomputernerd.smartledger.ui.LedgerApp
import dev.amacomputernerd.smartledger.ui.LedgerViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Rule
import org.junit.Test

class LedgerUiTest {
    @get:Rule val compose = createComposeRule()
    private val database = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, LedgerDatabase::class.java
    ).build()

    @After
    fun close() = database.close()

    private fun awaitText(text: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun footerCentersAddAndPlacesSettingsAfterPeople() {
        val model = LedgerViewModel(database)
        compose.setContent { LedgerApp(model) }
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
        add.performClick()
        compose.onNodeWithText("New transaction").assertIsDisplayed()
    }

    @Test
    fun customSplitRequiresAnExactTotal() {
        val ledger = database.ledger()
        runBlocking {
            ledger.addPerson("Alex")
            ledger.addPerson("Sam")
        }
        val model = LedgerViewModel(database)
        compose.setContent { LedgerApp(model) }
        compose.onNodeWithContentDescription("New transaction").performClick()
        compose.onNodeWithText("Amount").performTextInput("10.01")
        compose.onNodeWithText("Description").performTextInput("Dinner")
        awaitText("Alex")
        compose.onNodeWithText("Alex").performScrollTo().performClick()
        compose.onNodeWithText("Sam").performScrollTo().performClick()
        compose.onNodeWithText("$5.01").assertExists()
        compose.onNodeWithText("Custom").performScrollTo().performClick()
        compose.onNodeWithText("Share for Alex").performScrollTo().performTextInput("4.75")
        compose.onNodeWithText("Save transaction").assertIsNotEnabled()
        compose.onNodeWithText("Share for Sam").performScrollTo().performTextInput("5.26")
        compose.onNodeWithText("Save transaction").performScrollTo().performClick()
        awaitText("+$4.75")
        assertEquals(listOf(475L, 526L), runBlocking { ledger.balances().first().map { it.netCents } })
    }

    @Test
    fun recordAndSettleOutgoingExpense() {
        val model = LedgerViewModel(database)
        compose.setContent { LedgerApp(model) }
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
        compose.onNodeWithText("Lunch").performClick()
        compose.onNodeWithText("Mark as paid").performClick()
        awaitText("Outstanding: $0.00")
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Home").performClick()
        awaitText("Paid")
        compose.onAllNodesWithText("$0.00").assertCountEquals(3)
    }
}
