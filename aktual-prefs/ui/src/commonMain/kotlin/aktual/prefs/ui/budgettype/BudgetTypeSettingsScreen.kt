package aktual.prefs.ui.budgettype

import aktual.budget.model.BudgetType
import aktual.core.l10n.Strings
import aktual.core.nav.BackNavigator
import aktual.core.nav.SettingsHighlight
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.ColorParameters
import aktual.core.ui.Dimens
import aktual.core.ui.PortraitPreview
import aktual.core.ui.PreviewWithColors
import aktual.prefs.components.BudgetTypeGroup
import aktual.prefs.ui.SettingsListScaffold
import aktual.prefs.vm.budgettype.BudgetTypeSettingsState
import aktual.prefs.vm.budgettype.BudgetTypeSettingsViewModel
import aktual.theme.Colors
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel

@Composable
fun BudgetTypeSettingsScreen(
  back: BackNavigator,
  highlight: SettingsHighlight?,
  viewModel: BudgetTypeSettingsViewModel = metroViewModel<BudgetTypeSettingsViewModel>(),
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  BudgetTypeSettingsScaffold(
    state = state,
    highlight = highlight,
    onBack = back::invoke,
    onSelect = viewModel::requestSwitch,
  )

  state.switchingTo?.let { type ->
    SwitchBudgetTypeSheet(
      type = type,
      onConfirm = viewModel::confirmSwitch,
      onDismiss = viewModel::dismissSwitch,
    )
  }
}

@Composable
internal fun BudgetTypeSettingsScaffold(
  state: BudgetTypeSettingsState,
  onBack: () -> Unit,
  onSelect: (BudgetType) -> Unit,
  highlight: SettingsHighlight? = null,
) {
  SettingsListScaffold(
    title = Strings.commonBudgetType,
    description =
      Strings.settingsBudgetTypeDesc(state.budgetName.ifBlank { Strings.settingsBudgetUnnamed }),
    onBack = onBack,
    highlight = highlight,
  ) {
    item { BudgetTypeGroup(selected = state.type, onSelect = onSelect) }
    item {
      Text(
        modifier = Modifier.padding(horizontal = Dimens.VeryLarge),
        text = Strings.settingsBudgetTypeNote,
        style = typography.bodySmall,
        color = colors.textSecondary,
      )
    }
  }
}

@PortraitPreview
@Composable
private fun PreviewBudgetTypeSettingsScaffold(
  @PreviewParameter(ColorParameters::class) colors: Colors,
) =
  PreviewWithColors(colors) {
    BudgetTypeSettingsScaffold(
      state = BudgetTypeSettingsState(budgetName = "My Budget", type = Envelope),
      onBack = {},
      onSelect = {},
    )
  }
