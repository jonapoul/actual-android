package aktual.prefs.components

import aktual.budget.model.BudgetType
import aktual.core.l10n.Strings
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.ColorParameters
import aktual.core.ui.Dimens
import aktual.core.ui.PreviewWithColors
import aktual.core.ui.RadioOptionRow
import aktual.theme.Colors
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter

/** A card for choosing between the budget types, with a line explaining each */
@Composable
fun BudgetTypeGroup(
  selected: BudgetType,
  onSelect: (BudgetType) -> Unit,
  modifier: Modifier = Modifier,
) =
  PreferenceGroup(modifier = modifier, title = Strings.commonBudgetType) {
    Column(
      modifier = Modifier.fillMaxWidth().selectableGroup(),
      verticalArrangement = spacedBy(Dimens.Medium),
    ) {
      BudgetType.entries.forEach { type ->
        val isSelected = type == selected
        RadioOptionRow(isSelected = isSelected, onClick = { onSelect(type) }) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = spacedBy(Dimens.Small)) {
            Text(type.label())
            Text(
              text = type.hint(),
              style = typography.bodySmall,
              color = if (isSelected) colors.settingsCardText else colors.settingsCardTextSubdued,
            )
          }
        }
      }
    }
  }

@Composable
fun BudgetType.label(): String =
  when (this) {
    Envelope -> Strings.commonBudgetTypeEnvelope
    Tracking -> Strings.commonBudgetTypeTracking
  }

@Composable
private fun BudgetType.hint(): String =
  when (this) {
    Envelope -> Strings.commonBudgetTypeEnvelopeHint
    Tracking -> Strings.commonBudgetTypeTrackingHint
  }

@Preview
@Composable
private fun PreviewBudgetTypeGroup(@PreviewParameter(ColorParameters::class) colors: Colors) =
  PreviewWithColors(colors) { BudgetTypeGroup(selected = Envelope, onSelect = {}) }
