package aktual.budget.budgeting.ui

import aktual.budget.budgeting.vm.BudgetCategoryState
import aktual.test.setPreviewContent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class BudgetCategoryScaffoldTest {
  private val hidden = mutableListOf<Boolean>()
  private val edits = mutableListOf<String>()

  @Test
  fun `Hides the category from its menu`() =
    runCategoryTest(PREVIEW_CATEGORY) {
      onNodeWithTag(BudgetTags.CategoryMenu).performClick()
      onNodeWithText("Hide category").performClick()

      assertThat(hidden).containsExactly(true)
    }

  @Test
  fun `Unhides a hidden category from its menu`() =
    runCategoryTest(PREVIEW_CATEGORY.copy(isHidden = true)) {
      onNodeWithText("Food, Hidden").assertExists()
      onNodeWithTag(BudgetTags.CategoryMenu).performClick()
      onNodeWithText("Unhide category").performClick()

      assertThat(hidden).containsExactly(false)
    }

  @Test
  fun `No hide option when the group is hidden`() =
    runCategoryTest(PREVIEW_CATEGORY.copy(isHidden = true, isGroupHidden = true)) {
      onNodeWithTag(BudgetTags.CategoryMenu).performClick()
      onNodeWithText("Unhide category").assertDoesNotExist()
      onNodeWithText("Rename category").assertExists()
    }

  @Test
  fun `Renames and deletes from the menu`() =
    runCategoryTest(PREVIEW_CATEGORY) {
      onNodeWithTag(BudgetTags.CategoryMenu).performClick()
      onNodeWithText("Rename category").performClick()
      onNodeWithTag(BudgetTags.CategoryMenu).performClick()
      onNodeWithText("Delete category").performClick()

      assertThat(edits).containsExactly("rename Groceries", "delete Groceries")
    }

  @Test
  fun `Opens the automations for the selected month`() =
    runCategoryTest(PREVIEW_CATEGORY) {
      onNodeWithText("2 automations, 450.00 in October").assertExists()
      onNodeWithText("Budget automations").performClick()

      assertThat(edits).containsExactly("automations 2026-10")
    }

  @Test
  fun `Nothing moves when the automations load`() {
    var loadingTop = 0f
    runCategoryTest(PREVIEW_CATEGORY.copy(automations = Loading)) {
      onNodeWithText("Budget automations").assertExists()
      loadingTop = topOf("History")
    }
    runCategoryTest(PREVIEW_CATEGORY) { assertThat(topOf("History")).isEqualTo(loadingTop) }
    runCategoryTest(PREVIEW_CATEGORY.copy(automations = Failed)) {
      onNodeWithText("Couldn’t load automations").assertExists()
      assertThat(topOf("History")).isEqualTo(loadingTop)
    }
  }

  @Test
  fun `No automations row when goal templates are off`() =
    runCategoryTest(PREVIEW_CATEGORY.copy(automations = null)) {
      onNodeWithText("Budget automations").assertDoesNotExist()
    }

  @Test
  fun `Edits the note`() =
    runCategoryTest(PREVIEW_CATEGORY.copy(note = "Weekly shop")) {
      onNodeWithText("Weekly shop").performClick()
      onNodeWithText("Notes for Groceries").assertExists()
      onNodeWithText("Save").assertIsNotEnabled()

      onNode(hasSetTextAction()).performTextReplacement("Monthly shop")
      // A pointer click doesn't reach the sheet's buttons in desktop tests
      onNodeWithText("Save").performSemanticsAction(SemanticsActions.OnClick)
      waitForIdle()

      assertThat(edits).containsExactly("note Monthly shop")
    }

  @Test
  fun `Says when there is no note`() =
    runCategoryTest(PREVIEW_CATEGORY) { onNodeWithText("No notes").assertExists() }

  private fun runCategoryTest(state: BudgetCategoryState, test: ComposeUiTest.() -> Unit) =
    runComposeUiTest {
      // The shimmer never stops, so waiting for it to would hang
      mainClock.autoAdvance = (state as? Loaded)?.automations != Loading
      setPreviewContent {
        BudgetCategoryScaffold(
          state = state,
          onBack = {},
          onSelect = {},
          onViewTransactions = {},
          onEditAutomations = { edits += "automations $it" },
          onHide = { hidden += it },
          onSaveNote = { edits += "note $it" },
          onRename = { edits += "rename $it" },
          onDelete = { edits += "delete $it" },
        )
      }
      test()
    }

  private fun ComposeUiTest.topOf(text: String): Float =
    onNodeWithText(text).fetchSemanticsNode().positionInRoot.y
}
