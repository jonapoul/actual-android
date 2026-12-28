package aktual.budget.transactions.ui

import aktual.budget.model.Amount
import aktual.budget.model.TransactionId
import aktual.budget.model.TransactionsDensity
import aktual.budget.transactions.vm.BalanceChartState
import aktual.budget.transactions.vm.BalanceHistory
import aktual.budget.transactions.vm.BalancePoint
import aktual.budget.transactions.vm.LoadedAccount
import aktual.test.setPreviewContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isBetween
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.LocalDate

class BalanceChartTest {
  private val actions = mutableListOf<Action>()

  @Test
  fun `Picking a range`() = runChartTest {
    onNodeWithText("+200.00").assertExists()

    onNodeWithText("Past year").performClick()
    waitForIdle()
    onNodeWithText("Past 3 months").performClick()
    waitForIdle()

    assertThat(actions).containsExactly(Action.SetBalanceChartRange(ThreeMonths))
  }

  @Test
  fun `Dragging shows the balance at that point until it's let go`() = runChartTest {
    // when
    chart().performTouchInput {
      down(centerRight)
      moveTo(Offset(x = 1f, y = centerY))
    }
    waitForIdle()

    // then
    onNodeWithText("April 2025").assertExists()
    onNodeWithText("100.00").assertExists()
    onNodeWithText("Past year").assertDoesNotExist()

    // when
    chart().performTouchInput { up() }
    waitForIdle()

    // then
    onNodeWithText("Past year").assertExists()
    assertThat(actions).isEmpty()
  }

  @Test
  fun `Hovering shows the balance at that point`() = runChartTest {
    chart().performMouseInput { moveTo(center) }
    waitForIdle()
    onNodeWithText("May 2025").assertExists()

    chart().performMouseInput { exit() }
    waitForIdle()
    onNodeWithText("Past year").assertExists()
  }

  @Test
  fun `Scrolling collapses the chart without a gap above the list`() = runChartTest {
    // given
    val rowTop = firstRowTop()
    val sortTop = sortBarTop()

    // when
    scrollList(by = 50f)

    // then the row and the bar moved together
    assertThat(rowTop - firstRowTop()).isBetween(49.dp, 51.dp)
    assertThat(sortTop - sortBarTop()).isBetween(49.dp, 51.dp)

    // when
    scrollList(by = 400f)

    // then only the chart has gone
    assertThat(sortTop - sortBarTop()).isEqualTo(112.dp)

    // when
    scrollList(by = -450f)

    // then
    assertThat(sortBarTop()).isEqualTo(sortTop)
    assertThat(firstRowTop()).isEqualTo(rowTop)
  }

  @Test
  fun `Dense rows have no balance strip so the chart shows it`() =
    runChartTest(Dense) {
      // Only the column header
      onAllNodesWithText("Balance").assertCountEquals(1)
      onNodeWithText("3,412.60").assertExists()
    }

  @Test
  fun `Short windows have no chart`() =
    runChartTest(height = 400f) { onNodeWithText("Past year").assertDoesNotExist() }

  private fun ComposeUiTest.chart() =
    onNodeWithContentDescription("Balance chart, from 100.00 to 300.00")

  private fun ComposeUiTest.sortBarTop() =
    onNodeWithText("Newest first").getUnclippedBoundsInRoot().top

  private fun ComposeUiTest.firstRowTop() = onNodeWithText("Payee 0").getUnclippedBoundsInRoot().top

  private fun ComposeUiTest.scrollList(by: Float) {
    onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollBy) {
      it(0f, by)
    }
    waitForIdle()
  }

  private fun runChartTest(
    density: TransactionsDensity = Comfortable,
    height: Float = 1000f,
    test: ComposeUiTest.() -> Unit,
  ) =
    runSkikoComposeUiTest(size = Size(width = 400f, height = height)) {
      val transactions =
        List(size = 50) {
            TRANSACTION_1.copy(id = TransactionId("id-$it"), payee = "Payee $it", balance = Zero)
          }
          .toImmutableList()
      setPreviewContent {
        TransactionsScaffold(
          pagingData = previewPagingData(transactions),
          loadedAccount = LoadedAccount.SpecificAccount(PREVIEW_ACCOUNT),
          density = density,
          balance = PREVIEW_BALANCE,
          balanceChart = BalanceChartState(Year, HISTORY),
          onAction = { actions += it },
        )
      }
      waitUntil { onAllNodesWithText("Payee 0").fetchSemanticsNodes().isNotEmpty() }
      test()
    }

  private companion object {
    val HISTORY =
      BalanceHistory(
        points =
          persistentListOf(
            BalancePoint(LocalDate(2025, 4, 30), Amount(100.0)),
            BalancePoint(LocalDate(2025, 5, 31), Amount(50.0)),
            BalancePoint(LocalDate(2025, 6, 9), Amount(300.0)),
          ),
        isDaily = false,
      )
  }
}
