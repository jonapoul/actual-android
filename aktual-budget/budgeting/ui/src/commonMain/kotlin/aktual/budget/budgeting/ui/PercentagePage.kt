package aktual.budget.budgeting.ui

import aktual.budget.budgeting.vm.IncomeCategory
import aktual.budget.model.Amount
import aktual.budget.model.Template
import aktual.budget.model.Template.Percentage.Companion.ALL_INCOME
import aktual.budget.model.Template.Percentage.Companion.AVAILABLE_FUNDS
import aktual.core.l10n.Strings
import aktual.core.ui.AktualSlidingToggleButton
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.Dimens
import aktual.core.ui.HostedSheet
import aktual.core.ui.RadioOptionRow
import aktual.core.ui.SectionLabel
import aktual.core.ui.SheetPage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.datetime.YearMonth

@Composable
internal fun PercentagePage(
  template: Template.Percentage,
  month: YearMonth,
  incomeCategories: ImmutableList<IncomeCategory>,
  draftAmount: Amount?,
  onDraft: (Template?) -> Unit,
  onDelete: (() -> Unit)?,
  onConfirm: (Template) -> Unit,
  onDismiss: () -> Unit,
) {
  val percent = rememberTextFieldState(template.percent.toPlainText())
  val priority = rememberTextFieldState(template.priority.toString())
  val note = rememberTextFieldState(template.description.orEmpty())
  var isPrevious by remember { mutableStateOf(template.previous) }
  // Null until a source that exists is picked
  var source by remember {
    mutableStateOf(template.category.takeIf { template.isKnown(incomeCategories) })
  }
  var isPicking by remember { mutableStateOf(false) }

  val number = percent.decimal()?.takeIf { it <= MAX_PERCENT }
  val order = priority.number()
  val category = source
  val result =
    if (number == null || order == null || category == null) {
      null
    } else {
      Template.Percentage(number, isPrevious, category, order, note.note())
    }

  EditorPage(
    title = Strings.automationsPercentageTitle,
    result = result,
    onDelete = onDelete,
    onConfirm = onConfirm,
    onDismiss = onDismiss,
    picker =
      if (isPicking) {
        {
          SourcePage(
            selected = category,
            hasAvailableFunds = !isPrevious,
            incomeCategories = incomeCategories,
            onSelect = { source = it },
            onDismiss = { isPicking = false },
          )
        }
      } else {
        null
      },
  ) {
    Fields {
      TextInput(
        modifier = Modifier.width(96.dp),
        label = Strings.automationsPercentagePercent,
        state = percent,
        keyboardType = Decimal,
        isError = percent.text.isNotBlank() && number == null,
      )
      PickerField(
        modifier = Modifier.weight(1f),
        label = Strings.automationsPercentageOf,
        value = category.sourceName(incomeCategories),
        onClick = { isPicking = true },
      )
    }
    Labelled(label = Strings.automationsPercentageFrom) {
      AktualSlidingToggleButton(
        selected = isPrevious,
        options = PREVIOUS_OPTIONS,
        onSelect = { previous ->
          isPrevious = previous
          // There's no record of what was available last month
          if (previous && source.equals(AVAILABLE_FUNDS, ignoreCase = true)) source = null
        },
        string = {
          if (it) Strings.automationsPercentageLastMonth else Strings.automationsPercentageThisMonth
        },
      )
    }
    PriorityField(priority)
    TextInput(label = Strings.automationsNote, state = note)
    DraftPreview(result, month, draftAmount, onDraft)
  }
}

@Composable
private fun SourcePage(
  selected: String?,
  hasAvailableFunds: Boolean,
  incomeCategories: ImmutableList<IncomeCategory>,
  onSelect: (String) -> Unit,
  onDismiss: () -> Unit,
) =
  HostedSheet(onDismiss = onDismiss) {
    SheetPage(title = Strings.automationsPercentageSource) {
      Column(
        modifier = Modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(Dimens.Small),
      ) {
        RadioOptionRow(
          text = Strings.automationsPercentageAllIncome,
          isSelected = selected.equals(ALL_INCOME, ignoreCase = true),
          onClick = { close { onSelect(ALL_INCOME) } },
        )
        if (hasAvailableFunds) {
          RadioOptionRow(
            isSelected = selected.equals(AVAILABLE_FUNDS, ignoreCase = true),
            onClick = { close { onSelect(AVAILABLE_FUNDS) } },
          ) {
            Column {
              Text(Strings.automationsPercentageAvailable)
              Text(
                text = Strings.automationsPercentageAvailableMessage,
                style = typography.bodyMedium,
                color = colors.textTertiary,
              )
            }
          }
        }
        if (incomeCategories.isNotEmpty()) {
          SectionLabel(
            modifier = Modifier.padding(top = Dimens.Large),
            text = Strings.automationsPercentageCategories,
          )
        }
        incomeCategories.fastForEach { category ->
          RadioOptionRow(
            text = category.name,
            isSelected = selected == category.id.toString(),
            onClick = { close { onSelect(category.id.toString()) } },
          )
        }
      }
    }
  }

@Composable
private fun String?.sourceName(incomeCategories: ImmutableList<IncomeCategory>): String =
  when {
    this == null -> Strings.automationsPercentageChoose
    equals(ALL_INCOME, ignoreCase = true) -> Strings.automationsPercentageAllIncome
    equals(AVAILABLE_FUNDS, ignoreCase = true) -> Strings.automationsPercentageAvailable
    else -> incomeCategories.first { it.id.toString() == this }.name
  }

private fun Template.Percentage.isKnown(incomeCategories: ImmutableList<IncomeCategory>) =
  isAllIncome ||
    isAvailableFunds && !previous ||
    incomeCategories.any { it.id.toString() == category }

internal val NewPercentage =
  Template.Percentage(
    percent = 15.0,
    previous = false,
    category = ALL_INCOME,
    priority = DEFAULT_PRIORITY,
  )

private const val MAX_PERCENT = 100.0
private val PREVIOUS_OPTIONS = persistentListOf(false, true)
