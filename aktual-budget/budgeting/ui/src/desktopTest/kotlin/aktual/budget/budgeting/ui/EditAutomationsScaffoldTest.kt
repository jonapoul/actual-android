package aktual.budget.budgeting.ui

import aktual.budget.budgeting.domain.CleanupConfig
import aktual.budget.budgeting.domain.CleanupScope
import aktual.budget.budgeting.domain.PoolCleanup
import aktual.budget.budgeting.vm.AutomationItem
import aktual.budget.budgeting.vm.EditAutomationsState
import aktual.budget.model.ScheduleId
import aktual.budget.model.Template
import aktual.test.setPreviewContent
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.containsExactly
import kotlin.test.Test
import kotlinx.collections.immutable.persistentListOf
import kotlinx.datetime.DayOfWeek.MONDAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.serialization.json.JsonNull

@OptIn(ExperimentalTestApi::class)
class EditAutomationsScaffoldTest {
  private val actions = mutableListOf<EditAutomationsAction>()

  @Test
  fun `Edits a fixed amount`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS) {
      onNodeWithText("100.00 every week").performClick()
      type("Amount", "120")
      type("Every", "2")
      onNodeWithText("Done").performClick()
      waitForIdle()

      // Anything but monthly needs a start
      val edited =
        Template.Periodic(
          amount = 120.0,
          period = Template.Period(Week, amount = 2),
          starting = LocalDate(2026, 12, 1),
          priority = 1,
        )
      assertThat(actions).contains(EditAutomationsAction.Put(id = 0, edited))
    }

  @Test
  fun `Adds a long-term goal`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS) {
      onNodeWithText("Add").performClick()
      onNodeWithText("Already added").assertExists()
      onNodeWithText("Long-term goal").performClick()
      onNodeWithText("Done").assertIsNotEnabled()
      onAllNodesWithContentDescription("Navigate back").assertCountEquals(1)
      type("Balance to aim for", "1000")
      onNodeWithText("Done").performClick()
      waitForIdle()

      assertThat(actions)
        .containsExactly(EditAutomationsAction.Put(id = null, Template.LongTermGoal(1_000.0)))
      onNodeWithText("Add automation").assertDoesNotExist()
      onNodeWithText("Done").assertDoesNotExist()
    }

  @Test
  fun `Deletes from the editor`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS) {
      onNodeWithText("Cap the balance at 500.00").performClick()
      onAllNodesWithContentDescription("Navigate back").assertCountEquals(0)
      onNodeWithContentDescription("Delete automation").performClick()
      waitForIdle()

      assertThat(actions).containsExactly(EditAutomationsAction.DeleteItem(id = 2))
    }

  @Test
  fun `Turns a target into gradual spending`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS_MORE) {
      onNodeWithText("Every year, priority 1").assertExists()
      onNodeWithText("Save 1,200.00 by August 2027").performClick()
      onNodeWithText("Spend gradually before then").performScrollTo().performClick()
      // The target's month is on the first button and the start defaults to it on the second
      onAllNodesWithText("August 2027")[1].performScrollTo().performClick()
      onNodeWithText("Jun").performClick()
      onNodeWithText("Repeat").performScrollTo().performClick()
      onNodeWithText("Done").performScrollTo().performClick()
      waitForIdle()

      val spend =
        Template.Spend(1200.0, YearMonth(2027, 8), from = YearMonth(2027, 6), priority = 1)
      assertThat(actions).contains(EditAutomationsAction.Put(id = 0, spend))
    }

  @Test
  fun `Picks what to take a percentage of`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS_MORE) {
      onNodeWithText("10% of Salary").performClick()
      type("Percent", "12.5")
      onNodeWithText("Salary").performClick()
      onNodeWithText("Available funds").performClick()
      onNodeWithText("Last month").performClick()
      // Not something that can be taken from last month
      onNodeWithText("Done").assertIsNotEnabled()
      onNodeWithText("Choose").performClick()
      onNodeWithText("Available funds").assertDoesNotExist()
      onNodeWithText("All income").performClick()
      onNodeWithText("Done").performScrollTo().performClick()
      waitForIdle()

      val edited = Template.Percentage(12.5, previous = true, category = "all income", priority = 1)
      assertThat(actions).contains(EditAutomationsAction.Put(id = 1, edited))
    }

  @Test
  fun `Changes an average into weeks`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS_MORE) {
      onNodeWithText("Average of the last 3 months").performClick()
      onNodeWithText("Average of past weeks").performClick()
      type("Weeks to average", "4")
      onNodeWithText("Done").performScrollTo().performClick()
      waitForIdle()

      val weekly = Template.WeeklyAverage(4, MONDAY, 5.0, Percent, priority = 1)
      assertThat(actions).contains(EditAutomationsAction.Put(id = 2, weekly))
    }

  @Test
  fun `Edits the weight of what's left`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS_MORE) {
      onNodeWithText("Weight 2").performClick()
      type("Weight", "3")
      onNodeWithText("Done").performClick()
      waitForIdle()

      assertThat(actions).contains(EditAutomationsAction.Put(3, Template.Remainder(weight = 3.0)))
    }

  @Test
  fun `Explains conflicts and passed targets`() {
    runAutomationsTest(PREVIEW_AUTOMATIONS_CONFLICT) {
      onNodeWithText("These take 110% of Salary. The total can’t go over 100%.").assertExists()
    }
    runAutomationsTest(PREVIEW_AUTOMATIONS_MORE) {
      onNodeWithText("This month has passed, so it no longer budgets anything").assertExists()
    }
  }

  @Test
  fun `Edits a cleanup and its pool`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS_CLEANUP) {
      onNodeWithText("Sends leftover to To Budget\nReceives from Food pool")
        .performScrollTo()
        .performClick()
      onNodeWithText("Send leftover").performClick()
      type("Weight", "0")
      onNodeWithText("Done").assertIsNotEnabled()
      onNodeWithText("Only enough to cover overspending").performScrollTo().performClick()
      onNodeWithText("Done").performScrollTo().performClick()
      waitForIdle()

      val scope = CleanupScope(receives = true, onlyOverspending = true)
      val edited = CleanupConfig(pools = persistentListOf(PoolCleanup("Food", scope)))
      assertThat(actions).contains(EditAutomationsAction.SetCleanup(edited))
    }

  @Test
  fun `Sets up a cleanup with a new pool`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS) {
      onNodeWithText("Set up").performScrollTo().performClick()
      onNodeWithText("Add to a pool").performClick()
      type("New pool", "Bills")
      onNodeWithText("Create").performClick()
      onNodeWithText("Send leftover to pool").performClick()
      onNodeWithText("Done").performScrollTo().performClick()
      waitForIdle()

      val pool = PoolCleanup("Bills", CleanupScope(sends = true))
      assertThat(actions)
        .contains(
          EditAutomationsAction.SetCleanup(CleanupConfig(pools = persistentListOf(pool))),
        )
    }

  @Test
  fun `Reviews the note before switching back to it`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS) {
      onNodeWithContentDescription("Menu").performClick()
      onNodeWithText("Switch back to notes").performClick()
      assertThat(actions).contains(EditAutomationsAction.ReviewNote)
    }

  @Test
  fun `Types without an editor don't open`() {
    val unknown = AutomationItem(id = 0, Template.Unknown(JsonNull))
    runAutomationsTest(PREVIEW_AUTOMATIONS.copy(items = persistentListOf(unknown))) {
      onNodeWithText("Can only be edited in Actual for now").assertExists()
      onNodeWithText("From a newer version of Actual").performClick()
      onNodeWithText("Done").assertDoesNotExist()
    }
  }

  @Test
  fun `Changes the schedule and how it's covered`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS_SCHEDULES) {
      onNodeWithText("Save up, priority 1").assertExists()
      onNodeWithText("This schedule was completed or deleted. Choose another").assertExists()
      onNodeWithText("Gym schedule").performClick()
      onNodeWithText("Gym").performClick()
      onNodeWithText("Rent").performClick()
      onNodeWithText("Save up for the next one").performClick()
      onNodeWithText("Done").performScrollTo().performClick()
      waitForIdle()

      val edited = Template.Schedule("Rent", ScheduleId("rent"), priority = 1)
      assertThat(actions).contains(EditAutomationsAction.Put(id = 1, edited))
    }

  @Test
  fun `A new schedule has to be picked`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS_SCHEDULES) {
      onNodeWithText("Add").performClick()
      onNodeWithText("Cover a bill from your schedules").performClick()
      onNodeWithText("Done").assertIsNotEnabled()
      onNodeWithText("Choose").performClick()
      onNodeWithText("Phone bills").performClick()
      onNodeWithText("Done").performScrollTo().performClick()
      waitForIdle()

      val added = Template.Schedule("Phone bills", ScheduleId("phone"), priority = 1)
      assertThat(actions).contains(EditAutomationsAction.Put(id = null, added))
    }

  @Test
  fun `Describes percentages`() {
    val percentage = Template.Percentage(10.0, previous = false, category = "salary", priority = 1)
    val items =
      persistentListOf(
        AutomationItem(id = 0, percentage, source = "Salary"),
        AutomationItem(id = 1, percentage.copy(previous = true), source = "Salary"),
      )
    runAutomationsTest(PREVIEW_AUTOMATIONS.copy(items = items)) {
      onNodeWithText("10% of Salary").assertExists()
      onNodeWithText("10% of last month’s Salary").assertExists()
    }
  }

  @Test
  fun `Offers a cap when one is needed`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS_PROBLEM) {
      onNodeWithText("Needs a balance cap").assertExists()
      onNodeWithText("Add balance cap").performClick()
      type("Amount", "500")
      onNodeWithText("Done").performClick()
      waitForIdle()

      val cap = Template.Cap(amount = 500.0, period = Monthly)
      assertThat(actions).containsExactly(EditAutomationsAction.Put(id = null, cap))
    }

  @Test
  fun `Lists unreadable note lines`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS_UNREADABLE) {
      onNodeWithText("#template 50 evry month").assertExists()
      onNodeWithText("Add").assertDoesNotExist()
    }

  @Test
  fun `Asks before discarding changes`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS) {
      onNodeWithText("Discard changes?").assertDoesNotExist()
      // The toolbar's cross, not the button that reverts
      onAllNodes(hasContentDescription("Discard")).onLast().performClick()
      onNodeWithText("Discard changes?").assertExists()
      assertThat(actions).containsExactly()
      onNodeWithText("Keep editing").performClick()
    }

  private fun ComposeUiTest.type(label: String, text: String) =
    onNode(hasContentDescription(label) and hasSetTextAction()).performTextReplacement(text)

  private fun runAutomationsTest(
    state: EditAutomationsState,
    test: ComposeUiTest.() -> Unit,
  ) = runComposeUiTest {
    setPreviewContent {
      EditAutomationsScaffold(state = state, draftAmount = null, onAction = { actions += it })
    }
    test()
  }
}
