package aktual.budget.budgeting.ui

import aktual.budget.budgeting.vm.AutomationItem
import aktual.budget.model.Amount
import aktual.budget.model.Template
import aktual.budget.model.evaluateAmountInput
import aktual.budget.model.toInputText
import aktual.budget.schedules.components.ScheduleDateField
import aktual.core.icons.AktualIcons
import aktual.core.icons.Trash
import aktual.core.l10n.Plurals
import aktual.core.l10n.Strings
import aktual.core.ui.AktualButton
import aktual.core.ui.AktualExposedDropDownMenu
import aktual.core.ui.AktualIconButton
import aktual.core.ui.AktualSlidingToggleButton
import aktual.core.ui.AktualTextField
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.Dimens
import aktual.core.ui.HostedSheet
import aktual.core.ui.LocalNumberFormatConfig
import aktual.core.ui.SectionLabel
import aktual.core.ui.SheetHost
import aktual.core.ui.SheetPage
import aktual.core.ui.formattedString
import aktual.core.ui.stringLong
import aktual.core.ui.switch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
  month: YearMonth,
  hasCap: Boolean,
  hasGoal: Boolean,
  draftAmount: Amount?,
  onSheet: (AutomationSheet?) -> Unit,
  onAction: (EditAutomationsAction) -> Unit,
) =
  SheetHost(onDismiss = { onSheet(null) }) { host ->
    when (sheet) {
      Add ->
        HostedSheet(onDismiss = host.dismiss) {
          AddAutomationPage(
            hasCap = hasCap,
            hasGoal = hasGoal,
            onAdd = { onSheet(AutomationSheet.Edit(id = null, it, fromAdd = true)) },
          )
        }

      is Edit ->
        EditAutomationPage(
          template = sheet.template,
          month = month,
          draftAmount = draftAmount,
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
  hasCap: Boolean,
  hasGoal: Boolean,
  onAdd: (Template) -> Unit,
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
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 56.dp)
        .clickable(enabled = isEnabled, role = Button) { onAdd(template) }
        .padding(horizontal = Dimens.Medium, vertical = Dimens.Medium),
    horizontalArrangement = Arrangement.spacedBy(Dimens.VeryLarge),
    verticalAlignment = CenterVertically,
  ) {
    Icon(
      imageVector = AutomationItem(id = 0, template).icon(),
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

    is Refill -> {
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

    is Cap -> {
      val form = rememberCapForm(template, month)
      EditorPage(Strings.automationsCap, form.result(), onDelete, onConfirm, onDismiss) {
        CapFields(form)
      }
    }

    is LongTermGoal -> {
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

    // Can't be edited yet, so these never open
    is By,
    is Spend,
    is Simple,
    is Schedule,
    is Percentage,
    is Average,
    is WeeklyAverage,
    is Copy,
    is Remainder,
    is Invalid,
    is Unknown -> Unit
  }
}

// Can't be confirmed while the [result] is null
@Composable
private fun EditorPage(
  title: String,
  result: Template?,
  onDelete: (() -> Unit)?,
  onConfirm: (Template) -> Unit,
  onDismiss: () -> Unit,
  content: @Composable ColumnScope.() -> Unit,
) =
  HostedSheet(onDismiss = onDismiss) {
    SheetPage(
      title = title,
      titleTrailing =
        onDelete?.let { delete ->
          {
            AktualIconButton(
              imageVector = AktualIcons.Trash,
              contentDescription = Strings.automationsDelete,
              onClick = { dismiss(delete) },
            )
          }
        },
      buttons = {
        AktualButton(
          modifier = Modifier.weight(1f),
          text = Strings.commonCancel,
          variant = Secondary,
          onClick = { close() },
        )
        AktualButton(
          modifier = Modifier.weight(1f),
          kind = Primary,
          text = Strings.commonDone,
          isEnabled = result != null,
          onClick = { result?.let { dismiss { onConfirm(it) } } },
        )
      },
      content = content,
    )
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
  val result = form.result()
  val latestOnDraft by rememberUpdatedState(onDraft)
  SideEffect(result) { latestOnDraft(result) }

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

  if (result != null && draftAmount != null) {
    Text(
      text =
        Strings.automationsFixedPreview(draftAmount.formattedString(), month.month.stringLong()),
      style = typography.bodyMedium,
    )
  }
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
  HoldRow(checked = form.hold, onCheckedChange = { form.hold = it })
  TextInput(label = Strings.automationsNote, state = form.note)
}

@Composable
private fun HoldRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) =
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    horizontalArrangement = Arrangement.spacedBy(Dimens.VeryLarge),
    verticalAlignment = CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(text = Strings.automationsCapHold, style = typography.bodyLarge)
      Text(
        text = Strings.automationsCapHoldMessage,
        style = typography.bodyMedium,
        color = colors.textTertiary,
      )
    }
    Switch(checked = checked, onCheckedChange = null, colors = colors.switch())
  }

@Composable
private fun PriorityField(state: TextFieldState) = Fields {
  TextInput(
    modifier = Modifier.width(80.dp),
    label = Strings.automationsPriority,
    state = state,
    keyboardType = Number,
    isError = state.number() == null,
  )
  Text(
    modifier = Modifier.weight(1f).align(CenterVertically),
    text = Strings.automationsPriorityNote,
    style = typography.bodyMedium,
    color = colors.textTertiary,
  )
}

@Composable
private fun Fields(content: @Composable RowScope.() -> Unit) =
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(Dimens.VeryLarge),
    content = content,
  )

@Composable
private fun Labelled(
  label: String,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) =
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.Medium)) {
    Text(text = label, style = typography.labelLarge)
    content()
  }

@Composable
private fun TextInput(
  label: String,
  state: TextFieldState,
  modifier: Modifier = Modifier,
  keyboardType: KeyboardType = KeyboardType.Text,
  isError: Boolean = false,
) =
  Labelled(label = label, modifier = modifier) {
    AktualTextField(
      modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
      state = state,
      placeholderText = null,
      singleLine = true,
      isError = isError,
      keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    )
  }

@Composable
private fun rememberAmountState(amount: Double): TextFieldState =
  rememberTextFieldState(Amount(amount).toInputText())

// Whole currency units, as templates store them. Null unless it's more than zero
@Composable
@ReadOnlyComposable
private fun TextFieldState.amount(): Double? =
  evaluateAmountInput(text.toString(), LocalNumberFormatConfig.current.format)
    ?.takeIf { it > Zero }
    ?.toDouble()

// A blank amount hasn't been typed yet, so it isn't marked as wrong
@Composable
@ReadOnlyComposable
private fun TextFieldState.isInvalidAmount(): Boolean = text.isNotBlank() && amount() == null

private fun TextFieldState.number(): Int? = text.toString().trim().toIntOrNull()?.takeIf { it >= 0 }

private fun TextFieldState.note(): String? = text.toString().trim().ifEmpty { null }

@Composable
private fun Template.PeriodUnit.string(count: Int): String =
  when (this) {
    Day -> Plurals.automationsUnitDay(count)
    Week -> Plurals.automationsUnitWeek(count)
    Month -> Plurals.automationsUnitMonth(count)
    Year -> Plurals.automationsUnitYear(count)
  }

// packages/desktop-client/src/components/budget/goals/reducer.ts
private const val DEFAULT_PRIORITY = 1

private val NewPeriodic =
  Template.Periodic(
    amount = 0.0,
    period = Template.Period(Month, amount = 1),
    priority = DEFAULT_PRIORITY,
  )

internal val NewCap = Template.Cap(amount = 0.0, period = Monthly)

private val PERIOD_UNITS = Template.PeriodUnit.entries.toImmutableList()

private val CAP_PERIODS = persistentListOf<Template.LimitPeriod>(Daily, Weekly, Monthly)

private val WEEKDAYS = DayOfWeek.entries.toImmutableList()
