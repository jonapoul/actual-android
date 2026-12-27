package aktual.budget.budgeting.domain

import aktual.budget.model.Amount
import aktual.budget.model.CategoryId
import aktual.budget.model.Goal

internal data class CleanupResult(
  // Only the categories whose budget changed
  val budgets: Map<CategoryId, Amount>,
  // Sources outside a group aim for what they were left with
  val goals: Map<CategoryId, Goal>,
  // How many categories give to and take from To Budget, not counting groups
  val sources: Int,
  val sinks: Int,
  val warnings: List<CleanupWarning>,
)
