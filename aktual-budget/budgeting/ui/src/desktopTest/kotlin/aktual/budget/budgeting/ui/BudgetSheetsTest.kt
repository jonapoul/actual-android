package aktual.budget.budgeting.ui

import aktual.budget.budgeting.domain.NoteTarget
import aktual.budget.budgeting.vm.BudgetState
import aktual.budget.model.Amount
import aktual.budget.model.CategoryId
import aktual.budget.model.Goal
import aktual.test.setPreviewContent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import kotlin.test.Test
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.YearMonth

@OptIn(ExperimentalTestApi::class)
class BudgetSheetsTest {
  private val actions = mutableListOf<BudgetAction>()
  private val october = YearMonth(2026, 10)
  private val eatingOut = CategoryId("Eating out")
  private val utilities = CategoryId("Utilities")

  @Test
  fun `Cover sources are To Budget and categories with money left`() =
    runSheetTest(
      SheetRequest.CoverSheet(october, eatingOut),
    ) {
      onNodeWithText("To budget").assertExists()
      onNodeWithText("Utilities").assertExists()
      onNodeWithText("Rent").assertDoesNotExist()
    }

  @Test
  fun `Cover sources leave out To Budget when overbudgeted`() =
    runSheetTest(
      SheetRequest.CoverSheet(october, eatingOut),
      state = overbudgeted(),
    ) {
      onNodeWithText("To budget").assertDoesNotExist()
      onNodeWithText("Utilities").assertExists()
    }

  @Test
  fun `Transfers need a positive amount`() =
    runSheetTest(
      SheetRequest.TransferSheet(october, utilities),
    ) {
      // given
      type("0")
      confirm().assertIsNotEnabled()
      type(".1.")
      confirm().assertIsNotEnabled()

      // when
      repeat(times = 4) { press(onNodeWithContentDescription("Backspace")) }
      type("15")
      // A pointer click doesn't reach the sheet's buttons in desktop tests
      confirm().assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
      waitForIdle()

      // then To Budget is picked first
      assertThat(actions).containsExactly(TransferBudget(october, "15", utilities, to = null))
    }

  @Test
  fun `Funds an underfunded goal from To Budget`() =
    runSheetTest(
      SheetRequest.BalanceSheet(october, utilities),
      state = withGoal(Goal(Amount(150.0), isLongTerm = false)),
    ) {
      // given
      onNodeWithText("Underfunded by 50.00").assertExists()

      // when
      press(onNodeWithText("Fund goal from To Budget"))

      // then
      assertThat(actions).containsExactly(TransferAvailable(october, "50.00", utilities))
    }

  @Test
  fun `Funding a goal stops at To Budget`() =
    runSheetTest(
      SheetRequest.BalanceSheet(october, utilities),
      state = withGoal(Goal(Amount(2_000.0), isLongTerm = false)),
    ) {
      press(onNodeWithText("Fund goal from To Budget"))
      assertThat(actions).containsExactly(TransferAvailable(october, "620.00", utilities))
    }

  @Test
  fun `Funded and long-term goals can't be funded`() {
    val goals =
      listOf(
        Goal(Amount(100.0), isLongTerm = false) to "Fully funded",
        Goal(Amount(150.0), isLongTerm = true) to "Underfunded by 110.00",
      )
    for ([goal, label] in goals) {
      runSheetTest(SheetRequest.BalanceSheet(october, utilities), state = withGoal(goal)) {
        onNodeWithText(label).assertExists()
        onNodeWithText("Fund goal from To Budget").assertDoesNotExist()
      }
    }
    assertThat(actions).isEmpty()
  }

  @Test
  fun `Month summary shows the note and opens its editor`() {
    val target = NoteTarget.Month(october)
    runSheetTest(
      SheetRequest.SummarySheet(october),
      state = previewColumns(count = 2).copy(notes = persistentMapOf(target.id to "Holiday month")),
    ) {
      onNodeWithText("Holiday month").assertExists()
      press(onNodeWithText("Edit notes"))
      assertThat(actions).containsExactly(OpenSheet(SheetRequest.NoteSheet(october, target)))
    }
  }

  @Test
  fun `Group menu shows the note and opens its editor`() {
    val state = previewColumns(count = 2)
    val group = checkNotNull(state[october]).groups.first().id
    val target = NoteTarget.Group(group)
    runSheetTest(
      SheetRequest.GroupSheet(october, group),
      state = state.copy(notes = persistentMapOf(target.id to "Paid by card")),
    ) {
      onNodeWithText("Paid by card").assertExists()
      press(onNodeWithText("Edit notes"))
      assertThat(actions).containsExactly(OpenSheet(SheetRequest.NoteSheet(october, target)))
    }
  }

  @Test
  fun `Saves an edited note`() {
    val target = NoteTarget.Month(october)
    runSheetTest(SheetRequest.NoteSheet(october, target)) {
      onNodeWithText("Save").assertIsNotEnabled()
      onNode(hasSetTextAction()).performTextReplacement("Holiday month")
      press(onNodeWithText("Save"))
      assertThat(actions).containsExactly(SetNote(target, "Holiday month"))
    }
  }

  // Utilities has 100.00 budgeted and a balance of 40.00
  private fun withGoal(goal: Goal): BudgetState.Loaded {
    val state = previewColumns(count = 2)
    return state.copy(
      months =
        state.months
          .map { month ->
            month.copy(
              groups =
                month.groups
                  .map { group ->
                    group.copy(
                      categories =
                        group.categories
                          .map { if (it.id == utilities) it.copy(goal = goal) else it }
                          .toImmutableList(),
                    )
                  }
                  .toImmutableList(),
            )
          }
          .toImmutableList(),
    )
  }

  // Keys on the keypad, which only reach the sheet as semantics clicks in desktop tests
  private fun ComposeUiTest.type(keys: String) = keys.forEach { key ->
    press(onNode(hasText(key.toString()) and hasClickAction()))
  }

  private fun ComposeUiTest.press(node: SemanticsNodeInteraction) {
    node.performSemanticsAction(SemanticsActions.OnClick)
    waitForIdle()
  }

  private fun ComposeUiTest.confirm() = onNodeWithText("Transfer")

  private fun overbudgeted(): BudgetState.Loaded {
    val state = previewColumns(count = 2)
    return state.copy(
      months =
        state.months
          .map { month ->
            val summary = month.summary as Envelope
            month.copy(summary = summary.copy(toBudget = Amount(-10.0)))
          }
          .toImmutableList(),
    )
  }

  private fun runSheetTest(
    request: SheetRequest,
    state: BudgetState.Loaded = previewColumns(count = 2),
    test: ComposeUiTest.() -> Unit,
  ) = runComposeUiTest {
    setPreviewContent {
      BudgetSheets(request = request, state = state, onAction = { actions += it }, onDismiss = {})
    }
    test()
  }
}
