package aktual.prefs.vm.budgettype

import aktual.budget.model.BudgetType
import androidx.compose.runtime.Immutable

// switchingTo is the type waiting to be confirmed, or null when nothing is being asked
@Immutable
data class BudgetTypeSettingsState(
  val budgetName: String,
  val type: BudgetType,
  val switchingTo: BudgetType? = null,
)
