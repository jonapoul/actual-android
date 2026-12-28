package aktual.budget.budgeting.ui

import aktual.budget.model.Amount
import aktual.budget.model.Template
import aktual.budget.schedules.components.SchedulePicker
import aktual.budget.schedules.domain.Schedule
import aktual.core.l10n.Strings
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.HostedSheet
import aktual.core.ui.RadioOptionRow
import aktual.core.ui.formatted
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.datetime.YearMonth

@Composable
internal fun SchedulePage(
  template: Template.Schedule,
  month: YearMonth,
  schedules: ImmutableList<Schedule>,
  draftAmount: Amount?,
  onDraft: (Template?) -> Unit,
  onDelete: (() -> Unit)?,
  onConfirm: (Template) -> Unit,
  onDismiss: () -> Unit,
) {
  // Its name and ID, in case it isn't one that can be picked
  var linked by remember { mutableStateOf(template) }
  var isFull by remember { mutableStateOf(template.full) }
  var isPicking by remember { mutableStateOf(false) }
  val adjustment = rememberAdjustmentForm(template)
  val priority = rememberTextFieldState(template.priority.toString())
  val note = rememberTextFieldState(template.description.orEmpty())
  val schedule = remember(linked, schedules) { linked.findIn(schedules) }

  val order = priority.number()
  val [adjustBy, type] = adjustment.result()
  val result =
    if (linked.name.isNullOrEmpty() || order == null || !adjustment.isValid()) {
      null
    } else {
      linked.copy(
        full = isFull,
        adjustment = adjustBy,
        adjustmentType = type,
        priority = order,
        description = note.note(),
      )
    }

  EditorPage(
    title = Strings.automationsScheduleTitle,
    result = result,
    onDelete = onDelete,
    onConfirm = onConfirm,
    onDismiss = onDismiss,
    picker =
      if (isPicking) {
        {
          HostedSheet(onDismiss = { isPicking = false }) {
            SchedulePicker(
              selected = schedule?.id,
              options = schedules,
              completed = persistentListOf(),
              onSelect = { id ->
                close {
                  val name = schedules.first { it.id == id }.name
                  linked = linked.copy(name = name, scheduleId = id)
                }
              },
              onUnlink = null,
            )
          }
        }
      } else {
        null
      },
  ) {
    PickerField(
      label = Strings.automationsScheduleTitle,
      value = schedule?.name ?: linked.name ?: Strings.automationsPercentageChoose,
      onClick = { isPicking = true },
    )
    if (schedule != null) {
      Text(
        text = Strings.automationsScheduleNext(schedule.nextDate.formatted()),
        style = typography.bodyMedium,
        color = colors.textTertiary,
      )
    }
    FullOptions(isFull = isFull, onSelect = { isFull = it })
    AdjustmentFields(adjustment)
    PriorityField(priority)
    TextInput(label = Strings.automationsNote, state = note)
    DraftPreview(result, month, draftAmount, onDraft)
  }
}

@Composable
private fun FullOptions(isFull: Boolean, onSelect: (Boolean) -> Unit) =
  Column(modifier = Modifier.selectableGroup()) {
    FullOption(
      title = Strings.automationsScheduleSave,
      message = Strings.automationsScheduleSaveMessage,
      isSelected = !isFull,
      onClick = { onSelect(false) },
    )
    FullOption(
      title = Strings.automationsScheduleFull,
      message = Strings.automationsScheduleFullMessage,
      isSelected = isFull,
      onClick = { onSelect(true) },
    )
  }

@Composable
private fun FullOption(
  title: String,
  message: String,
  isSelected: Boolean,
  onClick: () -> Unit,
) =
  RadioOptionRow(isSelected = isSelected, onClick = onClick) {
    Column {
      Text(title)
      Text(text = message, style = typography.bodyMedium, color = colors.textTertiary)
    }
  }

// The same rule as the templates themselves use
private fun Template.Schedule.findIn(schedules: List<Schedule>): Schedule? {
  val id = scheduleId
  return schedules.singleOrNull { if (id == null) it.name == name else it.id == id }
}

internal val NewSchedule = Template.Schedule(priority = DEFAULT_PRIORITY)
