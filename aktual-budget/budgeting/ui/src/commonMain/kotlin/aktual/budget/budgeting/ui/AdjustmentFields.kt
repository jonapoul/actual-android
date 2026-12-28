package aktual.budget.budgeting.ui

import aktual.budget.model.Template
import aktual.core.l10n.Strings
import aktual.core.ui.AktualExposedDropDownMenu
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlin.math.absoluteValue
import kotlinx.collections.immutable.toImmutableList

internal enum class Adjustment(val sign: Int, val type: Template.AdjustmentType?) {
  NoChange(sign = 0, type = null),
  IncreasePercent(sign = 1, type = Percent),
  DecreasePercent(sign = -1, type = Percent),
  IncreaseAmount(sign = 1, type = Fixed),
  DecreaseAmount(sign = -1, type = Fixed),
}

internal class AdjustmentForm(
  initial: Adjustment,
  val percent: TextFieldState,
  val amount: TextFieldState,
) {
  var selected by mutableStateOf(initial)

  fun dropFixed() {
    if (selected.type == Fixed) selected = NoChange
  }

  // Null if it's not a number that can be used
  @Composable
  fun number(): Double? =
    when (selected) {
      NoChange -> null
      IncreasePercent -> percent.decimal()?.takeIf { it <= MAX_INCREASE }
      DecreasePercent -> percent.decimal()?.takeIf { it < MAX_DECREASE }
      IncreaseAmount,
      DecreaseAmount -> amount.amount()
    }

  @Composable fun isValid(): Boolean = selected == NoChange || number() != null

  @Composable
  fun result(): Pair<Double?, Template.AdjustmentType?> =
    number()?.let { it * selected.sign } to selected.type
}

@Composable
internal fun rememberAdjustmentForm(template: Template.Adjustable?): AdjustmentForm {
  val adjustBy = template?.adjustment?.absoluteValue ?: 0.0
  val isFixed = template?.adjustmentType == Fixed
  val percent =
    rememberTextFieldState(if (isFixed || adjustBy == 0.0) "" else adjustBy.toPlainText())
  val amount = rememberAmountState(if (isFixed) adjustBy else 0.0)
  return remember { AdjustmentForm(template.toAdjustment(), percent, amount) }
}

@Composable
internal fun AdjustmentFields(form: AdjustmentForm) = Fields {
  Labelled(label = Strings.automationsAdjust) {
    AktualExposedDropDownMenu(
      value = form.selected,
      onValueChange = { form.selected = it },
      options = ADJUSTMENTS,
      string = { it.string() },
    )
  }
  if (form.selected != NoChange) {
    val isFixed = form.selected.type == Fixed
    val state = if (isFixed) form.amount else form.percent
    TextInput(
      modifier = Modifier.weight(1f),
      label = if (isFixed) Strings.commonAmount else Strings.automationsPercentagePercent,
      state = state,
      keyboardType = Decimal,
      isError = state.text.isNotBlank() && form.number() == null,
    )
  }
}

@Composable
private fun Adjustment.string(): String =
  when (this) {
    NoChange -> Strings.automationsAdjustNone
    IncreasePercent -> Strings.automationsAdjustIncreasePercent
    DecreasePercent -> Strings.automationsAdjustDecreasePercent
    IncreaseAmount -> Strings.automationsAdjustIncreaseAmount
    DecreaseAmount -> Strings.automationsAdjustDecreaseAmount
  }

private fun Template.Adjustable?.toAdjustment(): Adjustment {
  val value = this?.adjustment ?: 0.0
  val isFixed = this?.adjustmentType == Fixed
  return when {
    value == 0.0 -> NoChange
    value > 0 -> if (isFixed) IncreaseAmount else IncreasePercent
    else -> if (isFixed) DecreaseAmount else DecreasePercent
  }
}

private const val MAX_INCREASE = 1000.0
private const val MAX_DECREASE = 100.0
private val ADJUSTMENTS = Adjustment.entries.toImmutableList()
