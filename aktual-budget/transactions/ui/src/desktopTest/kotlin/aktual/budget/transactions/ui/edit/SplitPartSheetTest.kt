package aktual.budget.transactions.ui.edit

import aktual.budget.model.AccountId
import aktual.budget.model.Amount
import aktual.budget.model.Operator
import aktual.budget.model.PayeeId
import aktual.budget.model.RuleId
import aktual.budget.model.ScheduleId
import aktual.budget.model.TransactionId
import aktual.budget.schedules.domain.Schedule
import aktual.budget.transactions.domain.SplitPart
import aktual.budget.transactions.vm.Transaction
import aktual.budget.transactions.vm.edit.SplitPartForm
import aktual.test.setPreviewContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlinx.collections.immutable.persistentListOf
import kotlinx.datetime.LocalDate

class SplitPartSheetTest {
  // Follows the part as the view model does
  private var part by mutableStateOf(PART)
  private val actions = mutableListOf<EditTransactionAction>()

  @Test
  fun `Picking a schedule goes back to the details`() = runComposeUiTest {
    setPreviewContent { Editor() }
    openDetails()

    onAllNodes(hasText("Schedule")).onLast().performClick()
    onNodeWithText("Monthly rent").performClick()
    waitForIdle()

    assertThat(actions).containsExactly(SetPartSchedule(PART.part.id, RENT.id))
    onNodeWithText("Split item").assertExists()
  }

  @Test
  fun `Saving a note goes back to the details`() = runComposeUiTest {
    setPreviewContent { Editor() }
    openDetails()

    onAllNodes(hasText("Notes")).onLast().performClick()
    onNode(hasSetTextAction()).performTextReplacement("Flat")
    onNodeWithText("Done").performClick()
    waitForIdle()

    assertThat(part.part.notes).isEqualTo("Flat")
    onNodeWithText("Split item").assertExists()
  }

  @Test
  fun `Removing the item closes its details`() = runComposeUiTest {
    setPreviewContent { Editor() }
    openDetails()

    onNodeWithText("Remove split").performClick()
    waitForIdle()

    assertThat(actions).containsExactly(RemoveSplit(PART.part.id))
    onNodeWithText("Split item").assertDoesNotExist()
  }

  private fun ComposeUiTest.openDetails() {
    onNodeWithText("Housing").performScrollTo().performClick()
    waitForIdle()
    onNodeWithText("Split item").assertExists()
  }

  @Composable
  private fun Editor() {
    val form = previewForm(TRANSACTION)
    EditTransactionScaffold(
      state =
        previewLoaded(
          TRANSACTION,
          form.copy(
            parts = persistentListOf(part),
            options = form.options.copy(schedules = persistentListOf(RENT)),
          ),
        ),
      error = null,
      onAction = { action ->
        actions += action
        when (action) {
          is SetPartSchedule ->
            part = part.copy(part = part.part.copy(schedule = action.schedule), schedule = RENT)
          is SetPartNotes -> part = part.copy(part = part.part.copy(notes = action.notes))
          else -> Unit
        }
      },
    )
  }

  private companion object {
    val TRANSACTION =
      Transaction(
        id = TransactionId("split"),
        date = LocalDate(2026, 12, 1),
        account = "Current",
        payee = null,
        notes = null,
        category = null,
        amount = Amount(-850.0),
        balance = Amount(1000.0),
        split = Parent,
        totalChildren = 1,
      )

    val PART =
      SplitPartForm(
        part = SplitPart(TransactionId("part"), Amount(-850.0)),
        payeeName = "Landlord",
        categoryName = "Housing",
      )

    val RENT =
      Schedule(
        id = ScheduleId("rent"),
        name = "Monthly rent",
        ruleId = RuleId("rule"),
        nextDate = LocalDate(2027, 1, 1),
        isCompleted = false,
        postsTransaction = false,
        customUpcomingLength = null,
        payeeId = PayeeId("landlord"),
        payeeName = "Landlord",
        accountId = AccountId("current"),
        accountName = "Current",
        amount = Amount(-850.0),
        amountOp = Operator.Is,
        date = LocalDate(2027, 1, 1),
        status = Scheduled,
      )
  }
}
