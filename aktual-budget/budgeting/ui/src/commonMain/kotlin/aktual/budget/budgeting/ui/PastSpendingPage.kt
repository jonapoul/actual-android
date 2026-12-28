package aktual.budget.budgeting.ui

import aktual.budget.model.Amount
import aktual.budget.model.Template
import aktual.core.l10n.Strings
import aktual.core.ui.AktualExposedDropDownMenu
import aktual.core.ui.RadioOptionRow
import aktual.core.ui.stringLong
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.util.fastForEach
import kotlinx.datetime.DayOfWeek.MONDAY
import kotlinx.datetime.YearMonth

private enum class PastMode {
  MonthAverage,
  WeekAverage,
  CopyMonth,
}

private class PastSpendingForm(
  private val original: Template,
  val months: TextFieldState,
  val weeks: TextFieldState,
  val adjustment: AdjustmentForm,
  val priority: TextFieldState,
  val note: TextFieldState,
) {
  private var pickedMode by mutableStateOf(original.mode())
  var weekday by mutableStateOf((original as? WeeklyAverage)?.weekday ?: MONDAY)

  var mode: PastMode
    get() = pickedMode
    set(value) {
      // Upstream drops fixed amounts here, since a weekly average adds them once a week
      if (value != pickedMode) adjustment.dropFixed()
      pickedMode = value
    }

  val count: TextFieldState
    get() = if (mode == WeekAverage) weeks else months

  @Composable
  fun result(): Template? {
    val count = count.number()?.takeIf { it > 0 }
    val priority = priority.number()
    val isValid = mode == CopyMonth || adjustment.isValid()
    if (count == null || priority == null || !isValid) return null
    val [adjustBy, type] = adjustment.result()
    val note = note.note()
    return when (mode) {
      MonthAverage -> Template.Average(count, adjustBy, type, priority, note)
      WeekAverage -> Template.WeeklyAverage(count, weekday, adjustBy, type, priority, note)
      CopyMonth -> Template.Copy(count, (original as? Copy)?.limit, priority, note)
    }
  }
}

/** For [Template.Average], [Template.WeeklyAverage] and [Template.Copy] */
@Composable
internal fun PastSpendingPage(
  template: Template.Prioritised,
  month: YearMonth,
  draftAmount: Amount?,
  onDraft: (Template?) -> Unit,
  onDelete: (() -> Unit)?,
  onConfirm: (Template) -> Unit,
  onDismiss: () -> Unit,
) {
  val form = rememberPastSpendingForm(template)
  val result = form.result()
  EditorPage(Strings.automationsHistory, result, onDelete, onConfirm, onDismiss) {
    PastSpendingFields(form)
    DraftPreview(result, month, draftAmount, onDraft)
  }
}

@Composable
private fun rememberPastSpendingForm(template: Template.Prioritised): PastSpendingForm {
  val initialMonths =
    (template as? Average)?.numMonths ?: (template as? Copy)?.lookBack ?: DEFAULT_MONTHS
  val initialWeeks = (template as? WeeklyAverage)?.numWeeks ?: DEFAULT_WEEKS
  val months = rememberTextFieldState(initialMonths.toString())
  val weeks = rememberTextFieldState(initialWeeks.toString())
  val adjustment = rememberAdjustmentForm(template as? Adjustable)
  val priority = rememberTextFieldState(template.priority.toString())
  val note = rememberTextFieldState(template.note().orEmpty())
  return remember { PastSpendingForm(template, months, weeks, adjustment, priority, note) }
}

@Composable
private fun ColumnScope.PastSpendingFields(form: PastSpendingForm) {
  Column(modifier = Modifier.selectableGroup()) {
    PastMode.entries.fastForEach { mode ->
      RadioOptionRow(
        text = mode.string(),
        isSelected = form.mode == mode,
        onClick = { form.mode = mode },
      )
    }
  }

  Fields {
    val count = form.count.number()
    TextInput(
      modifier = Modifier.weight(1f),
      label =
        when (form.mode) {
          MonthAverage -> Strings.automationsHistoryMonthsCount
          WeekAverage -> Strings.automationsHistoryWeeksCount
          CopyMonth -> Strings.automationsHistoryCopyCount
        },
      state = form.count,
      keyboardType = Number,
      isError = count == null || count < 1,
    )
    if (form.mode == WeekAverage) {
      Labelled(modifier = Modifier.weight(1f), label = Strings.automationsHistoryWeekday) {
        AktualExposedDropDownMenu(
          value = form.weekday,
          onValueChange = { form.weekday = it },
          options = WEEKDAYS,
          string = { it.stringLong() },
        )
      }
    }
  }

  if (form.mode != CopyMonth) AdjustmentFields(form.adjustment)
  PriorityField(form.priority)
  TextInput(label = Strings.automationsNote, state = form.note)
}

@Composable
private fun PastMode.string(): String =
  when (this) {
    MonthAverage -> Strings.automationsHistoryMonths
    WeekAverage -> Strings.automationsHistoryWeeks
    CopyMonth -> Strings.automationsHistoryCopy
  }

private fun Template.mode(): PastMode =
  when (this) {
    is WeeklyAverage -> WeekAverage
    is Copy -> CopyMonth
    is Average,
    is By,
    is Cap,
    is Invalid,
    is LongTermGoal,
    is Percentage,
    is Periodic,
    is Refill,
    is Remainder,
    is Schedule,
    is Simple,
    is Spend,
    is Unknown -> MonthAverage
  }

private fun Template.note(): String? =
  (this as? Average)?.description
    ?: (this as? WeeklyAverage)?.description
    ?: (this as? Copy)?.description

internal val NewAverage = Template.Average(numMonths = DEFAULT_MONTHS, priority = DEFAULT_PRIORITY)

private const val DEFAULT_MONTHS = 3
private const val DEFAULT_WEEKS = 12

// Percentages, from validateAutomation.ts upstream
