package aktual.budget.budgeting.vm

import aktual.budget.model.Amount
import aktual.budget.model.BudgetType
import aktual.budget.model.Goal
import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.datetime.YearMonth

@Immutable
sealed interface BudgetCategoryState {
  // [hasAutomations] leaves room for their card, once goal templates are known to be on
  data class Loading(val hasAutomations: Boolean) : BudgetCategoryState

  // Deleted, or the budget failed to load
  data object Failed : BudgetCategoryState

  data class Loaded(
    val type: BudgetType,
    val name: String,
    val group: String,
    val isIncome: Boolean,
    val isHidden: Boolean,
    // Its categories read as hidden too, and only the group can be unhidden, as upstream
    val isGroupHidden: Boolean,
    val selected: YearMonth,
    val current: YearMonth,
    // Oldest first, up to twelve months ending at the month the screen opened on
    val history: ImmutableList<CategoryHistoryMonth>,
    // Null if goal templates are off, or the category can't have them
    val automations: AutomationsSummary? = null,
    val note: String = "",
  ) : BudgetCategoryState {
    val selectedMonth: CategoryHistoryMonth?
      get() = history.firstOrNull { it.month == selected }
  }
}

@Immutable
sealed interface AutomationsSummary {
  data object Loading : AutomationsSummary

  data object Failed : AutomationsSummary

  data class Ready(
    val count: Int,
    // What they'd budget in the selected month with unlimited funds. Null if they have errors
    val projected: Amount?,
    val hasUnreadableLines: Boolean,
  ) : AutomationsSummary
}

// Amounts keep their transaction sign, so spending is negative
@Immutable
data class CategoryHistoryMonth(
  val month: YearMonth,
  val budgeted: Amount,
  val spent: Amount,
  val balance: Amount,
  val carryover: Boolean,
  val goal: Goal? = null,
)
