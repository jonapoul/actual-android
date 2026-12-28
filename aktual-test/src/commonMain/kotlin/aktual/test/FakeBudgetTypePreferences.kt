package aktual.test

import aktual.budget.model.BudgetType
import aktual.prefs.BudgetTypePreferences

class FakeBudgetTypePreferences(budgetType: BudgetType = Envelope) : BudgetTypePreferences {
  override val budgetType = InMemoryPreference(budgetType)
}
