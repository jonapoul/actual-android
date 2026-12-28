package aktual.prefs.vm.budgettype

import aktual.budget.model.BudgetType
import aktual.budget.model.DbMetadataKey.Companion.BudgetName
import aktual.budget.utils.BudgetLocalPreferences
import aktual.di.BudgetScope
import aktual.di.ViewModelContext
import aktual.di.newScope
import aktual.prefs.BudgetTypePreferences
import aktual.prefs.vm.collectAsState
import aktual.prefs.vm.launchAndSet
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cash.molecule.launchMolecule
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** packages/desktop-client/src/components/settings/BudgetTypeSettings.tsx */
@Stable
@ViewModelKey
@ContributesIntoMap(BudgetScope::class)
class BudgetTypeSettingsViewModel
internal constructor(
  private val preferences: BudgetTypePreferences,
  localPreferences: BudgetLocalPreferences,
  viewModelContext: ViewModelContext,
) : ViewModel(viewModelContext.newScope()) {
  private val requested = MutableStateFlow<BudgetType?>(null)

  val state: StateFlow<BudgetTypeSettingsState> =
    viewModelScope.launchMolecule(Immediate) {
      val type by collectAsState(preferences.budgetType)
      val switchingTo by requested.collectAsState()
      val budgetName by remember { localPreferences.observe(BudgetName) }.collectAsState()
      BudgetTypeSettingsState(
        budgetName = budgetName.orEmpty(),
        type = type,
        // Another device can switch to the same type while this one is still asking
        switchingTo = switchingTo.takeIf { it != type },
      )
    }

  fun requestSwitch(type: BudgetType) = requested.update { type }

  fun dismissSwitch() = requested.update { null }

  fun confirmSwitch() {
    val type = state.value.switchingTo
    requested.update { null }
    if (type != null) launchAndSet(preferences.budgetType, type)
  }
}
