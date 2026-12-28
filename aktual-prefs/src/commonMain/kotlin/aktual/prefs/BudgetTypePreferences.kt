package aktual.prefs

import aktual.budget.model.BudgetType
import androidx.compose.runtime.Stable

// How the open budget plans money, synced to every device using it. Only available in budget scope
@Stable
interface BudgetTypePreferences {
  val budgetType: Preference<BudgetType>
}
