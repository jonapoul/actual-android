package aktual.budget.budgeting.ui

import aktual.budget.budgeting.vm.AutomationItem
import aktual.budget.budgeting.vm.EditAutomationsState
import aktual.budget.budgeting.vm.IncomeCategory
import aktual.budget.model.Amount
import aktual.budget.model.Template
import aktual.budget.schedules.components.ScheduleDateField
import aktual.budget.schedules.domain.Schedule
import aktual.core.icons.material.MaterialIcons
import aktual.core.icons.material.SwapHoriz
import aktual.core.l10n.Plurals
import aktual.core.l10n.Strings
import aktual.core.ui.AktualExposedDropDownMenu
import aktual.core.ui.AktualSlidingToggleButton
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.Dimens
import aktual.core.ui.HostedSheet
import aktual.core.ui.SectionLabel
import aktual.core.ui.SheetHost
import aktual.core.ui.SheetPage
import aktual.core.ui.stringLong
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus

@Composable
internal fun AutomationSheets(
  sheet: AutomationSheet,
  state: EditAutomationsState.Loaded,
  draftAmount: Amount?,
  onSheet: (AutomationSheet?) -> Unit,
  onAction: (EditAutomationsAction) -> Unit,
) =
  SheetHost(onDismiss = { onSheet(null) }) { host ->
    when (sheet) {
      Add ->
        HostedSheet(onDismiss = host.dismiss) {
          AddAutomationPage(
            month = state.month,
            hasCap = state.hasCap,
            hasGoal = state.hasGoal,
            hasCleanup = state.cleanup.isConfigured,
            onAdd = { onSheet(AutomationSheet.Edit(id = null, it, fromAdd = true)) },
            onAddCleanup = { onSheet(Cleanup) },
          )
        }

      Cleanup ->
        CleanupPage(
          cleanup = state.cleanup,
          pools = state.pools,
          onConfirm = { onAction(EditAutomationsAction.SetCleanup(it)) },
          onDismiss = host.dismiss,
        )

      is Edit ->
        EditAutomationPage(
          template = sheet.template,
          month = state.month,
          draftAmount = draftAmount,
          incomeCategories = state.incomeCategories,
          schedules = state.schedules,
          onDraft = { onAction(EditAutomationsAction.SetDraft(it)) },
          onDelete = sheet.id?.let { id -> { onAction(EditAutomationsAction.DeleteItem(id)) } },
          onConfirm = { onAction(EditAutomationsAction.Put(sheet.id, it)) },
          // The sheet shows a back arrow for anything but its own dismiss
          onDismiss =
            if (sheet.fromAdd) {
              { onSheet(Add) }
            } else {
              host.dismiss
            },
        )
    }
  }

@Composable
internal fun AddAutomationPage(
  month: YearMonth,
  hasCap: Boolean,
  hasGoal: Boolean,
  hasCleanup: Boolean,
  onAdd: (Template) -> Unit,
  onAddCleanup: () -> Unit,
) =
  SheetPage(title = Strings.automationsAdd) {
    Column {
      TypeRow(
        template = NewPeriodic,
        title = Strings.automationsFixed,
        message = Strings.automationsFixedMessage,
        onAdd = onAdd,
      )
      TypeRow(
        template = newBy(month),
        title = Strings.automationsByTitle,
        message = Strings.automationsByMessage,
        onAdd = onAdd,
      )
      TypeRow(
        template = NewSchedule,
        title = Strings.automationsScheduleTitle,
        message = Strings.automationsScheduleMessage,
        onAdd = onAdd,
      )
      TypeRow(
        template = NewPercentage,
        title = Strings.automationsPercentageTitle,
        message = Strings.automationsPercentageMessage,
        onAdd = onAdd,
      )
      TypeRow(
        template = NewAverage,
        title = Strings.automationsHistory,
        message = Strings.automationsHistoryMessage,
        onAdd = onAdd,
      )
      TypeRow(
        template = Template.Remainder(weight = 1.0),
        title = Strings.automationsRemainder,
        message = Strings.automationsRemainderMessage,
        onAdd = onAdd,
      )
      TypeRow(
        template = Template.Refill(DEFAULT_PRIORITY),
        title = Strings.automationsRefill,
        message = Strings.automationsRefillMessage,
        onAdd = onAdd,
      )
      SectionLabel(
        modifier = Modifier.padding(top = Dimens.VeryLarge),
        text = Strings.automationsLimits,
      )
      TypeRow(
        template = NewCap,
        title = Strings.automationsCap,
        message = if (hasCap) Strings.automationsAlreadyAdded else Strings.automationsCapMessage,
        isEnabled = !hasCap,
        onAdd = onAdd,
      )
      TypeRow(
        template = Template.LongTermGoal(amount = 0.0),
        title = Strings.automationsGoal,
        message = if (hasGoal) Strings.automationsAlreadyAdded else Strings.automationsGoalMessage,
        isEnabled = !hasGoal,
        onAdd = onAdd,
      )
      TypeRow(
        icon = MaterialIcons.SwapHoriz,
        title = Strings.budgetingCleanup,
        message = if (hasCleanup) Strings.automationsAlreadyAdded else Strings.cleanupMessage,
        isEnabled = !hasCleanup,
        onClick = onAddCleanup,
      )
    }
  }

@Composable
private fun TypeRow(
  template: Template,
  title: String,
  message: String,
  onAdd: (Template) -> Unit,
  isEnabled: Boolean = true,
) =
  TypeRow(
    icon = AutomationItem(id = 0, template).icon(),
    title = title,
    message = message,
    isEnabled = isEnabled,
    onClick = { onAdd(template) },
  )

@Composable
private fun TypeRow(
  icon: ImageVector,
  title: String,
  message: String,
  isEnabled: Boolean,
  onClick: () -> Unit,
) =
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 56.dp)
        .clickable(enabled = isEnabled, role = Button, onClick = onClick)
        .padding(horizontal = Dimens.Medium, vertical = Dimens.Medium),
    horizontalArrangement = Arrangement.spacedBy(Dimens.VeryLarge),
    verticalAlignment = CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (isEnabled) colors.accentText else colors.textTertiary,
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = typography.bodyLarge,
        color = if (isEnabled) colors.text else colors.textTertiary,
      )
      Text(text = message, style = typography.bodyMedium, color = colors.textTertiary)
    }
  }

@Composable
internal fun EditAutomationPage(
  template: Template,
  month: YearMonth,
  draftAmount: Amount?,
  incomeCategories: ImmutableList<IncomeCategory>,
  schedules: ImmutableList<Schedule>,
  onDraft: (Template?) -> Unit,
  onDelete: (() -> Unit)?,
  onConfirm: (Template) -> Unit,
  onDismiss: () -> Unit,
) {
  when (template) {
    is Periodic -> {
      val form = rememberFixedForm(template, month)
      EditorPage(Strings.automationsFixed, form.result(), onDelete, onConfirm, onDismiss) {
        FixedFields(form, month, draftAmount, onDraft)
      }
    }

    is Refill -> RefillPage(template, onDelete, onConfirm, onDismiss)

    is Cap -> {
      val form = rememberCapForm(template, month)
      EditorPage(Strings.automationsCap, form.result(), onDelete, onConfirm, onDismiss) {
        CapFields(form)
      }
    }

    is LongTermGoal -> GoalPage(template, onDelete, onConfirm, onDismiss)

    is By ->
      SaveByDatePage(
        initial = SaveByDate(template),
        month = month,
        draftAmount = draftAmount,
        onDraft = onDraft,
        onDelete = onDelete,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
      )

    is Spend ->
      SaveByDatePage(
        initial = SaveByDate(template),
        month = month,
        draftAmount = draftAmount,
        onDraft = onDraft,
        onDelete = onDelete,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
      )

    is Percentage ->
      PercentagePage(
        template = template,
        month = month,
        incomeCategories = incomeCategories,
        draftAmount = draftAmount,
        onDraft = onDraft,
        onDelete = onDelete,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
      )

    is Template.Schedule ->
      SchedulePage(
        template = template,
        month = month,
        schedules = schedules,
        draftAmount = draftAmount,
        onDraft = onDraft,
        onDelete = onDelete,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
      )

    is Average,
    is WeeklyAverage,
    is Copy ->
      PastSpendingPage(
        template = template,
        month = month,
        draftAmount = draftAmount,
        onDraft = onDraft,
        onDelete = onDelete,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
      )

    is Remainder -> RemainderPage(template, onDelete, onConfirm, onDismiss)

    // Can't be edited yet, so these never open
    is Simple,
    is Invalid,
    is Unknown -> Unit
  }
}

@Composable
private fun RefillPage(
  template: Template.Refill,
  onDelete: (() -> Unit)?,
  onConfirm: (Template) -> Unit,
  onDismiss: () -> Unit,
) {
  val priority = rememberTextFieldState(template.priority.toString())
  val note = rememberTextFieldState(template.description.orEmpty())
  val result = priority.number()?.let { Template.Refill(it, note.note()) }
  EditorPage(Strings.automationsRefill, result, onDelete, onConfirm, onDismiss) {
    Text(
      text = Strings.automationsRefillMessage,
      style = typography.bodyMedium,
      color = colors.textTertiary,
    )
    PriorityField(priority)
    TextInput(label = Strings.automationsNote, state = note)
  }
}

@Composable
private fun GoalPage(
  template: Template.LongTermGoal,
  onDelete: (() -> Unit)?,
  onConfirm: (Template) -> Unit,
  onDismiss: () -> Unit,
) {
  val amount = rememberAmountState(template.amount)
  val note = rememberTextFieldState(template.description.orEmpty())
  val result = amount.amount()?.let { Template.LongTermGoal(it, note.note()) }
  EditorPage(Strings.automationsGoal, result, onDelete, onConfirm, onDismiss) {
    TextInput(
      label = Strings.automationsGoalAmount,
      state = amount,
      keyboardType = Decimal,
      isError = amount.isInvalidAmount(),
    )
    Text(
      text = Strings.automationsGoalNote,
      style = typography.bodyMedium,
      color = colors.textTertiary,
    )
    TextInput(label = Strings.automationsNote, state = note)
  }
}

private class FixedForm(
  private val original: Template.Periodic,
  private val month: YearMonth,
  val amount: TextFieldState,
  val interval: TextFieldState,
  val priority: TextFieldState,
  val note: TextFieldState,
) {
  var unit by mutableStateOf(original.period.unit)
  private var picked by mutableStateOf(original.starting)

  var starting: LocalDate
    get() = picked ?: month.firstDay
    set(value) {
      picked = value
    }

  // Upstream leaves the start out of monthly amounts until it's set
  @Composable
  fun result(): Template.Periodic? {
    val amount = amount.amount()
    val interval = interval.number()?.takeIf { it > 0 }
    val priority = priority.number()
    if (amount == null || interval == null || priority == null) return null
    val isMonthly = unit == Month && interval == 1
    return original.copy(
      amount = amount,
      period = Template.Period(unit, interval),
      starting = if (isMonthly) picked else starting,
      priority = priority,
      description = note.note(),
    )
  }
}

@Composable
private fun rememberFixedForm(template: Template.Periodic, month: YearMonth): FixedForm {
  val amount = rememberAmountState(template.amount)
  val interval = rememberTextFieldState(template.period.amount.toString())
  val priority = rememberTextFieldState(template.priority.toString())
  val note = rememberTextFieldState(template.description.orEmpty())
  return remember { FixedForm(template, month, amount, interval, priority, note) }
}

@Composable
private fun ColumnScope.FixedFields(
  form: FixedForm,
  month: YearMonth,
  draftAmount: Amount?,
  onDraft: (Template?) -> Unit,
) {
  Fields {
    TextInput(
      modifier = Modifier.weight(1f),
      label = Strings.commonAmount,
      state = form.amount,
      keyboardType = Decimal,
      isError = form.amount.isInvalidAmount(),
    )
    TextInput(
      modifier = Modifier.width(64.dp),
      label = Strings.automationsFixedEvery,
      state = form.interval,
      keyboardType = Number,
      isError = form.interval.number().let { it == null || it < 1 },
    )
    val count = form.interval.number() ?: 1
    Labelled(label = Strings.automationsFixedPeriod) {
      AktualExposedDropDownMenu(
        value = form.unit,
        onValueChange = { form.unit = it },
        options = PERIOD_UNITS,
        string = { it.string(count) },
      )
    }
  }
  ScheduleDateField(
    label = Strings.automationsFixedStarting,
    date = form.starting,
    onDateChange = { form.starting = it },
  )
  PriorityField(form.priority)
  TextInput(label = Strings.automationsNote, state = form.note)

  DraftPreview(form.result(), month, draftAmount, onDraft)
}

private class CapForm(
  private val original: Template.Cap,
  private val month: YearMonth,
  val amount: TextFieldState,
  val note: TextFieldState,
) {
  var period by mutableStateOf(original.period)
  var hold by mutableStateOf(original.hold)
  private var picked by mutableStateOf(original.start)

  private val start: LocalDate
    get() = picked ?: month.firstDay

  // Weekly caps count this day of the week
  var weekday: DayOfWeek
    get() = start.dayOfWeek
    set(value) {
      picked = start.plus(value.isoDayNumber - start.dayOfWeek.isoDayNumber, DAY)
    }

  @Composable
  fun result(): Template.Cap? {
    val amount = amount.amount() ?: return null
    return original.copy(
      amount = amount,
      hold = hold,
      period = period,
      start = if (period == Weekly) start else picked,
      description = note.note(),
    )
  }
}

@Composable
private fun rememberCapForm(template: Template.Cap, month: YearMonth): CapForm {
  val amount = rememberAmountState(template.amount)
  val note = rememberTextFieldState(template.description.orEmpty())
  return remember { CapForm(template, month, amount, note) }
}

@Composable
private fun ColumnScope.CapFields(form: CapForm) {
  TextInput(
    label = Strings.commonAmount,
    state = form.amount,
    keyboardType = Decimal,
    isError = form.amount.isInvalidAmount(),
  )
  Labelled(label = Strings.automationsFixedEvery) {
    AktualSlidingToggleButton(
      selected = form.period,
      options = CAP_PERIODS,
      onSelect = { form.period = it },
      string = { period ->
        when (period) {
          Daily -> Strings.automationsCapDay
          Weekly -> Strings.automationsCapWeek
          Monthly -> Strings.automationsCapMonth
        }
      },
    )
  }
  if (form.period == Weekly) {
    Labelled(label = Strings.automationsCapWeekday) {
      AktualExposedDropDownMenu(
        value = form.weekday,
        onValueChange = { form.weekday = it },
        options = WEEKDAYS,
        string = { it.stringLong() },
      )
    }
  }
  if (form.period != Monthly) {
    Text(
      text = Strings.automationsCapMultiplied,
      style = typography.bodyMedium,
      color = colors.textTertiary,
    )
  }
  SwitchRow(
    title = Strings.automationsCapHold,
    message = Strings.automationsCapHoldMessage,
    checked = form.hold,
    onCheckedChange = { form.hold = it },
  )
  TextInput(label = Strings.automationsNote, state = form.note)
}

@Composable
internal fun Template.PeriodUnit.string(count: Int): String =
  when (this) {
    Day -> Plurals.automationsUnitDay(count)
    Week -> Plurals.automationsUnitWeek(count)
    Month -> Plurals.automationsUnitMonth(count)
    Year -> Plurals.automationsUnitYear(count)
  }

// packages/desktop-client/src/components/budget/goals/reducer.ts
internal const val DEFAULT_PRIORITY = 1

private val NewPeriodic =
  Template.Periodic(
    amount = 0.0,
    period = Template.Period(Month, amount = 1),
    priority = DEFAULT_PRIORITY,
  )

internal val NewCap = Template.Cap(amount = 0.0, period = Monthly)

private val PERIOD_UNITS = Template.PeriodUnit.entries.toImmutableList()

private val CAP_PERIODS = persistentListOf<Template.LimitPeriod>(Daily, Weekly, Monthly)

internal val WEEKDAYS = DayOfWeek.entries.toImmutableList()
