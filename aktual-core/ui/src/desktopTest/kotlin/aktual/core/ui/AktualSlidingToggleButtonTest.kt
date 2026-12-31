package aktual.core.ui

import aktual.test.setPreviewContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlinx.collections.immutable.persistentListOf

class AktualSlidingToggleButtonTest {
  private var selected by mutableStateOf("Day")

  @Test
  fun `Only the chosen option is selected`() = runComposeUiTest {
    // given
    setPreviewContent {
      AktualSlidingToggleButton(
        selected = selected,
        options = OPTIONS,
        onSelect = { selected = it },
      )
    }
    onNodeWithText("Day").assertIsSelected()
    onNodeWithText("Week").assertIsNotSelected()

    // when
    onNodeWithText("Week").performClick()

    // then
    onNodeWithText("Day").assertIsNotSelected()
    onNodeWithText("Week").assertIsSelected()
  }

  @Test
  fun `A disabled option still shows as selected`() = runComposeUiTest {
    setPreviewContent {
      AktualSlidingToggleButton(
        selected = selected,
        options = OPTIONS,
        onSelect = { selected = it },
        isEnabled = false,
      )
    }

    onNodeWithText("Day").assertIsSelected().assertIsNotEnabled()
  }

  private companion object {
    val OPTIONS = persistentListOf("Day", "Week")
  }
}
