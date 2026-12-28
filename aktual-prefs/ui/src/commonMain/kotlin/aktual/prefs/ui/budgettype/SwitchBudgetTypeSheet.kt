package aktual.prefs.ui.budgettype

import aktual.budget.model.BudgetType
import aktual.core.l10n.Strings
import aktual.core.ui.AktualButton
import aktual.core.ui.AktualModalBottomSheet
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.ColorParameters
import aktual.core.ui.PreviewWithColors
import aktual.core.ui.SheetPage
import aktual.theme.Colors
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter

@Composable
internal fun SwitchBudgetTypeSheet(
  type: BudgetType,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AktualModalBottomSheet(onDismissRequest = onDismiss) {
    SwitchBudgetTypeSheetContent(type = type, onConfirm = onConfirm, onDismiss = onDismiss)
  }
}

@Composable
internal fun SwitchBudgetTypeSheetContent(
  type: BudgetType,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  SheetPage(
    modifier = modifier,
    title =
      when (type) {
        Envelope -> Strings.settingsBudgetTypeSwitchEnvelope
        Tracking -> Strings.settingsBudgetTypeSwitchTracking
      },
    buttons = {
      AktualButton(
        modifier = Modifier.weight(1f),
        text = Strings.commonCancel,
        kind = Normal,
        variant = Secondary,
        onClick = onDismiss,
      )
      AktualButton(
        modifier = Modifier.weight(1f),
        text = Strings.settingsBudgetTypeSwitch,
        kind = Primary,
        onClick = onConfirm,
      )
    },
  ) {
    Text(
      text = Strings.settingsBudgetTypeNote,
      style = typography.bodyLarge,
      color = colors.pageTextLight,
    )
  }
}

@Preview
@Composable
private fun PreviewSwitchBudgetTypeSheet(@PreviewParameter(ColorParameters::class) colors: Colors) =
  PreviewWithColors(colors, isModal = true) {
    SwitchBudgetTypeSheetContent(type = Tracking, onConfirm = {}, onDismiss = {})
  }
