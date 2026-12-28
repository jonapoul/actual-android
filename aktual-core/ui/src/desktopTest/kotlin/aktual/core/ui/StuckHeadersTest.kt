package aktual.core.ui

import aktual.test.setPreviewContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isGreaterThan
import kotlin.test.Test

class StuckHeadersTest {
  private val clicks = mutableListOf<String>()
  private val listState = LazyListState(firstVisibleItemIndex = 10)

  @Test
  fun `Clicking a stuck header doesn't click the row underneath`() = runHeaderTest {
    onNodeWithTag(HEADER).performTouchInput { click() }
    waitForIdle()

    assertThat(clicks).isEmpty()
  }

  @Test
  fun `Buttons in a stuck header still click`() = runHeaderTest {
    onNodeWithText("Button").performTouchInput { click() }
    waitForIdle()

    assertThat(clicks).containsExactly("button")
  }

  @Test
  fun `Dragging a stuck header scrolls the list`() = runHeaderTest {
    onNodeWithTag(HEADER).performTouchInput { swipeUp() }
    waitForIdle()

    assertThat(listState.firstVisibleItemIndex).isGreaterThan(10)
  }

  @Test
  fun `A replaced header scrolls away behind the top bar`() = runComposeUiTest {
    val state = LazyListState()
    setPreviewContent {
      val stuck = StuckHeaders(state, topBar = 100.dp)
      LazyColumn(modifier = Modifier.height(400.dp), state = state) {
        for (section in 0..1) {
          stuckHeader(key = "header-$section", stuck = stuck) { modifier ->
            Box(modifier.testTag("header-$section").fillMaxWidth().height(40.dp))
          }
          items(count = 20) { Box(Modifier.fillMaxWidth().height(40.dp)) }
        }
      }
    }

    // The second header is the 22nd item, so its row starts 840dp down the list
    suspend fun assertTops(scroll: Dp, first: Dp, second: Dp) {
      state.scrollToItem(0, with(density) { scroll.roundToPx() })
      waitForIdle()
      onNodeWithTag("header-0").assertTopPositionInRootIsEqualTo(first)
      onNodeWithTag("header-1").assertTopPositionInRootIsEqualTo(second)
    }

    assertTops(scroll = 640.dp, first = 100.dp, second = 200.dp)
    assertTops(scroll = 720.dp, first = 80.dp, second = 120.dp)
    assertTops(scroll = 740.dp, first = 60.dp, second = 100.dp)
    assertTops(scroll = 780.dp, first = 20.dp, second = 100.dp)
    assertTops(scroll = 820.dp, first = (-20).dp, second = 100.dp)
  }

  private fun runHeaderTest(block: suspend ComposeUiTest.() -> Unit) = runComposeUiTest {
    setPreviewContent {
      val stuck = StuckHeaders(listState, topBar = 50.dp)
      LazyColumn(modifier = Modifier.height(400.dp), state = listState) {
        stuckHeader(key = "header", stuck = stuck) { modifier ->
          Box(modifier = modifier.testTag(HEADER).fillMaxWidth().height(100.dp)) {
            Text(modifier = Modifier.clickable { clicks += "button" }, text = "Button")
          }
        }
        items(count = 50) { index ->
          Box(Modifier.fillMaxWidth().height(40.dp).clickable { clicks += "row $index" })
        }
      }
    }
    block()
  }

  private companion object {
    const val HEADER = "header"
  }
}
