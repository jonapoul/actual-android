package aktual.budget.budgeting.ui

import aktual.budget.model.Amount
import aktual.budget.model.Template
import aktual.budget.model.evaluateAmountInput
import aktual.budget.model.toInputText
import aktual.core.icons.AktualIcons
import aktual.core.icons.Trash
import aktual.core.l10n.Strings
import aktual.core.ui.AktualButton
import aktual.core.ui.AktualIconButton
import aktual.core.ui.AktualTextField
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.Dimens
import aktual.core.ui.HostedSheet
import aktual.core.ui.LocalNumberFormatConfig
import aktual.core.ui.SheetPage
import aktual.core.ui.formattedString
import aktual.core.ui.stringLong
import aktual.core.ui.switch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minus
import kotlinx.datetime.plus

// Can't be confirmed while the [result] is null
@Composable
internal fun EditorPage(
  title: String,
  result: Template?,
  onDelete: (() -> Unit)?,
  onConfirm: (Template) -> Unit,
  onDismiss: () -> Unit,
  // Shown instead of the fields, which keep their values
  picker: (@Composable () -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) =
  HostedSheet(onDismiss = onDismiss) {
    if (picker != null) {
      picker()
      return@HostedSheet
    }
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

@Composable
internal fun SwitchRow(
  title: String,
  message: String?,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) =
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    horizontalArrangement = Arrangement.spacedBy(Dimens.VeryLarge),
    verticalAlignment = CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title, style = typography.bodyLarge)
      if (message != null) {
        Text(
          text = message,
          style = typography.bodyMedium,
          color = colors.textTertiary,
        )
      }
    }
    Switch(checked = checked, onCheckedChange = null, colors = colors.switch())
  }

@Composable
internal fun PriorityField(state: TextFieldState) = Fields {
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
internal fun Fields(content: @Composable RowScope.() -> Unit) =
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(Dimens.VeryLarge),
    content = content,
  )

@Composable
internal fun Labelled(
  label: String,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) =
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.Medium)) {
    Text(text = label, style = typography.labelLarge)
    content()
  }

@Composable
internal fun TextInput(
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
internal fun rememberAmountState(amount: Double): TextFieldState =
  rememberTextFieldState(Amount(amount).toInputText())

// Whole currency units, as templates store them. Null unless it's more than zero
@Composable
@ReadOnlyComposable
internal fun TextFieldState.amount(): Double? =
  evaluateAmountInput(text.toString(), LocalNumberFormatConfig.current.format)
    ?.takeIf { it > Zero }
    ?.toDouble()

// A blank amount hasn't been typed yet, so it isn't marked as wrong
@Composable
@ReadOnlyComposable
internal fun TextFieldState.isInvalidAmount(): Boolean = text.isNotBlank() && amount() == null

internal fun TextFieldState.number(): Int? =
  text.toString().trim().toIntOrNull()?.takeIf { it >= 0 }

internal fun TextFieldState.note(): String? = text.toString().trim().ifEmpty { null }

// Up to 1 decimal place is common, but any number is allowed
internal fun TextFieldState.decimal(): Double? =
  text.toString().trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }

internal fun Double.toPlainText(): String = toString().removeSuffix(".0")

/** Works out what the [result] would budget by itself in the [month] */
@Composable
internal fun DraftPreview(
  result: Template?,
  month: YearMonth,
  draftAmount: Amount?,
  onDraft: (Template?) -> Unit,
) {
  val latestOnDraft by rememberUpdatedState(onDraft)
  SideEffect(result) { latestOnDraft(result) }
  if (result != null && draftAmount != null) {
    Text(
      text =
        Strings.automationsFixedPreview(draftAmount.formattedString(), month.month.stringLong()),
      style = typography.bodyMedium,
    )
  }
}

/** A field that opens a picker */
@Composable
internal fun PickerField(
  label: String,
  value: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) =
  Labelled(label = label, modifier = modifier) {
    AktualButton(modifier = Modifier.fillMaxWidth(), text = value, onClick = onClick)
  }

@Composable
internal fun MonthPickerPage(
  title: String,
  value: YearMonth,
  onSelect: (YearMonth) -> Unit,
  onDismiss: () -> Unit,
) =
  HostedSheet(onDismiss = onDismiss) {
    SheetPage(title = title) {
      MonthPickerContent(
        value = value,
        range = value.minus(PICKER_YEARS, YEAR)..value.plus(PICKER_YEARS, YEAR),
        current = null,
        onSelect = { month -> close { onSelect(month) } },
      )
    }
  }

private const val PICKER_YEARS = 50
