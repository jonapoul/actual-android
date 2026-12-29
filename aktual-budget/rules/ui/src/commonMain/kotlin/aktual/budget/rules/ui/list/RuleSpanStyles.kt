package aktual.budget.rules.ui.list

import aktual.core.ui.AktualTheme
import aktual.theme.Colors
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.SpanStyle

/** @property missing for text standing in for a missing name, like "(deleted)" */
internal data class RuleSpanStyles(
  val default: SpanStyle,
  val highlighted: SpanStyle,
  val missing: SpanStyle = default.copy(fontStyle = Italic),
)

@Composable
internal fun rememberRuleSpanStyles(
  colors: Colors = AktualTheme.colors,
  typography: Typography = AktualTheme.typography,
): RuleSpanStyles =
  remember(colors, typography) {
    RuleSpanStyles(
      default = typography.labelMedium.copy(color = colors.pillText).toSpanStyle(),
      highlighted = typography.labelMedium.copy(color = colors.pillTextHighlighted).toSpanStyle(),
    )
  }
