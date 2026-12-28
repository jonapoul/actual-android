package aktual.budget.budgeting.ui

import aktual.budget.budgeting.vm.EditAutomationsState
import aktual.budget.model.Template
import aktual.test.setPreviewContent
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.containsExactly
import kotlin.test.Test
import kotlinx.datetime.LocalDate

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
  fun `Types without an editor don't open`() =
    runAutomationsTest(PREVIEW_AUTOMATIONS_FROM_NOTES) {
      onNodeWithText("Can only be edited in Actual for now").assertExists()
      onNodeWithText("Phone bills schedule").performClick()
      onNodeWithText("Done").assertDoesNotExist()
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
