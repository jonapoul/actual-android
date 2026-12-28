package aktual.budget.budgeting.ui

import aktual.budget.model.Amount
import aktual.budget.model.Template
import aktual.core.l10n.Strings
import aktual.core.ui.AktualExposedDropDownMenu
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.stringLong
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import kotlinx.datetime.YearMonth
import kotlinx.datetime.plus

private enum class MonthPick {
  Target,
  SpendFrom,
}

private class SaveByDateForm(
  initial: SaveByDate,
  val amount: TextFieldState,
  val repeat: TextFieldState,
  val priority: TextFieldState,
  val note: TextFieldState,
) {
  var target by mutableStateOf(initial.month)
  var isSpending by mutableStateOf(initial.spendFrom != null)
  var isRepeating by mutableStateOf(initial.annual != null || initial.repeat != null)
  // Only months and years are allowed
  var unit by
    mutableStateOf<Template.PeriodUnit>(
      if (initial.annual == false || initial.annual == null && initial.repeat != null) {
        Month
      } else {
        Year
      },
    )
  private var pickedFrom by mutableStateOf(initial.spendFrom)

  var spendFrom: YearMonth
    get() = pickedFrom ?: target
    set(value) {
      pickedFrom = value
    }

  val isSpendingTooLate: Boolean
    get() = isSpending && spendFrom > target

  @Composable
  fun result(): Template? {
    val amount = amount.amount()
    val priority = priority.number()
    val repeat = repeat.number()?.takeIf { it > 0 }
    val isValid = !isSpendingTooLate && (!isRepeating || repeat != null)
    if (amount == null || priority == null || !isValid) return null
    return SaveByDate(
        amount = amount,
        month = target,
        spendFrom = if (isSpending) spendFrom else null,
        annual = if (isRepeating) unit == Year else null,
        repeat = if (isRepeating) repeat else null,
        priority = priority,
        description = note.note(),
      )
      .toTemplate()
  }
}

@Composable
internal fun SaveByDatePage(
  initial: SaveByDate,
  month: YearMonth,
  draftAmount: Amount?,
  onDraft: (Template?) -> Unit,
  onDelete: (() -> Unit)?,
  onConfirm: (Template) -> Unit,
  onDismiss: () -> Unit,
) {
  val amount = rememberAmountState(initial.amount)
  val repeat = rememberTextFieldState((initial.repeat ?: 1).toString())
  val priority = rememberTextFieldState(initial.priority.toString())
  val note = rememberTextFieldState(initial.description.orEmpty())
  val form = remember { SaveByDateForm(initial, amount, repeat, priority, note) }
  var pick by remember { mutableStateOf<MonthPick?>(null) }
  val result = form.result()

  EditorPage(
    title = Strings.automationsByTitle,
    result = result,
    onDelete = onDelete,
    onConfirm = onConfirm,
    onDismiss = onDismiss,
    picker = pick?.let { { MonthPick(it, form, onDismiss = { pick = null }) } },
  ) {
    SaveByDateFields(form, onPick = { pick = it })
    DraftPreview(result, month, draftAmount, onDraft)
  }
}

@Composable
private fun MonthPick(pick: MonthPick, form: SaveByDateForm, onDismiss: () -> Unit) =
  when (pick) {
    Target ->
      MonthPickerPage(
        title = Strings.automationsByTitle,
        value = form.target,
        onSelect = { form.target = it },
        onDismiss = onDismiss,
      )

    SpendFrom ->
      MonthPickerPage(
        title = Strings.automationsBySpendFrom,
        value = form.spendFrom,
        onSelect = { form.spendFrom = it },
        onDismiss = onDismiss,
      )
  }

@Composable
private fun ColumnScope.SaveByDateFields(form: SaveByDateForm, onPick: (MonthPick) -> Unit) {
  Fields {
    TextInput(
      modifier = Modifier.weight(1f),
      label = Strings.commonAmount,
      state = form.amount,
      keyboardType = Decimal,
      isError = form.amount.isInvalidAmount(),
    )
    PickerField(
      modifier = Modifier.weight(1f),
      label = Strings.automationsByMonth,
      value = form.target.stringLong(),
      onClick = { onPick(Target) },
    )
  }

  SwitchRow(
    title = Strings.automationsByRepeat,
    message = null,
    checked = form.isRepeating,
    onCheckedChange = { form.isRepeating = it },
  )
  if (form.isRepeating) {
    val count = form.repeat.number()
    Fields {
      TextInput(
        modifier = Modifier.width(64.dp),
        label = Strings.automationsFixedEvery,
        state = form.repeat,
        keyboardType = Number,
        isError = count == null || count < 1,
      )
      Labelled(label = Strings.automationsFixedPeriod) {
        AktualExposedDropDownMenu(
          value = form.unit,
          onValueChange = { form.unit = it },
          options = REPEAT_UNITS,
          string = { it.string(count ?: 1) },
        )
      }
    }
  }

  SwitchRow(
    title = Strings.automationsBySpend,
    message = Strings.automationsBySpendMessage,
    checked = form.isSpending,
    onCheckedChange = { form.isSpending = it },
  )
  if (form.isSpending) {
    PickerField(
      label = Strings.automationsBySpendFrom,
      value = form.spendFrom.stringLong(),
      onClick = { onPick(SpendFrom) },
    )
    if (form.isSpendingTooLate) {
      Text(
        text = Strings.automationsProblemSpendAfterTarget,
        style = typography.bodyMedium,
        color = colors.errorText,
      )
    }
  }

  PriorityField(form.priority)
  TextInput(label = Strings.automationsNote, state = form.note)
}

internal fun newBy(month: YearMonth) =
  Template.By(
    amount = 0.0,
    month = month.plus(1, YEAR),
    annual = true,
    repeat = 1,
    priority = DEFAULT_PRIORITY,
  )

private val REPEAT_UNITS = persistentListOf<Template.PeriodUnit>(Month, Year)
