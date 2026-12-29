package aktual.core.ui

import aktual.test.setPreviewContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import kotlin.test.Test

class AnimatedFlowRowTest {
  private val items = mutableStateListOf<String>()
  private val clicks = mutableListOf<String>()

  @Test
  fun `Items with equal keys are all shown`() = runComposeUiTest {
    // given
    items += listOf("a", "a", "b")

    // when
    setPreviewContent { Chips() }

    // then
    onAllNodesWithText("a").assertCountEquals(2)
    onNodeWithText("b").assertExists()
  }

  @Test
  fun `A removed item ignores taps while it animates out`() = runComposeUiTest {
    // given
    items += listOf("a", "b")
    setPreviewContent { Chips() }
    val bounds = onNodeWithText("b").getBoundsInRoot()
    mainClock.autoAdvance = false

    // when
    items.remove("b")
    mainClock.advanceTimeByFrame()
    mainClock.advanceTimeByFrame()
    onRoot().performTouchInput {
      val x = ((bounds.left + bounds.right) / 2).toPx()
      val y = ((bounds.top + bounds.bottom) / 2).toPx()
      click(Offset(x, y))
    }

    // then
    onNodeWithText("b").assertDoesNotExist()
    assertThat(clicks).isEmpty()
  }

  @Test
  fun `Rows scrolled into view are already in place`() = runComposeUiTest {
    // given a list that recycles its rows, each with different text widths
    val listState = LazyListState()
    setPreviewContent {
      LazyColumn(state = listState, modifier = Modifier.size(width = 300.dp, height = 200.dp)) {
        items(count = 100) { row ->
          Box {
            AnimatedFlowRow {
              item { Text("x".repeat(1 + row * 7 % 20)) }
              item { Text("Row $row") }
            }
          }
        }
      }
    }
    mainClock.autoAdvance = false

    // when
    for (first in 1..40) {
      runOnUiThread { listState.requestScrollToItem(first) }
      mainClock.advanceTimeByFrame()
    }
    mainClock.advanceTimeByFrame()

    // then
    val rows = 40..44
    val onArrival = rows.map { onNodeWithText("Row $it").getBoundsInRoot() }
    mainClock.advanceTimeBy(milliseconds = 2_000)
    assertThat(onArrival).isEqualTo(rows.map { onNodeWithText("Row $it").getBoundsInRoot() })
  }

  @Test
  fun `Items slide when one before them is removed`() = runComposeUiTest {
    // given
    items += listOf("aaaaaaaaaa", "b")
    setPreviewContent { Chips() }
    val before = onNodeWithText("b").getBoundsInRoot().left
    mainClock.autoAdvance = false

    // when
    items.remove("aaaaaaaaaa")
    val lefts =
      List(size = 120) {
        mainClock.advanceTimeByFrame()
        onNodeWithText("b").getBoundsInRoot().left
      }

    // then
    assertThat(lefts.last()).isEqualTo(0.dp)
    assertThat(lefts.any { it > 0.dp && it < before }).isTrue()
  }

  @Composable
  private fun Chips() = AnimatedFlowRow {
    items.forEach { text ->
      item(key = text) {
        Text(text = text, modifier = Modifier.clickable { clicks += text })
      }
    }
  }
}
