package aktual.budget.budgeting.ui

import aktual.budget.budgeting.vm.NoteReview
import aktual.test.isEqualToList
import aktual.test.setPreviewContent
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import assertk.assertThat
import kotlin.test.Test
import kotlinx.collections.immutable.persistentListOf

@OptIn(ExperimentalTestApi::class)
internal class SwitchToNotesScaffoldTest {
  private val actions = mutableListOf<EditAutomationsAction>()

  @Test
  fun `Switches with the edited note`() = runReviewTest {
    onNodeWithContentDescription("Category note").performTextReplacement("#template 5")
    onNodeWithText("Switch to notes").performScrollTo().performClick()
    onNodeWithText("Cancel").performScrollTo().performClick()
    assertThat(actions.toList())
      .isEqualToList(
        EditAutomationsAction.SwitchToNotes("#template 5"),
        CancelReview,
      )
  }

  @Test
  fun `Shows what's wrong with the note`() =
    runReviewTest(PREVIEW_REVIEW.copy(skipped = 1, unreadableLines = persistentListOf("#goal x"))) {
      onNodeWithText("Fix this line to switch:\n#goal x").performScrollTo().assertIsDisplayed()
      onNodeWithText("1 automation can’t be written as text and will be lost.")
        .performScrollTo()
        .assertIsDisplayed()
    }

  private fun runReviewTest(
    review: NoteReview = PREVIEW_REVIEW,
    block: ComposeUiTest.() -> Unit,
  ) = runComposeUiTest {
    setPreviewContent { SwitchToNotesScaffold(review, onAction = { actions += it }) }
    block()
  }
}
